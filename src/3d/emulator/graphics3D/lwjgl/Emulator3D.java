package emulator.graphics3D.lwjgl;

import emulator.AppSettings;
import emulator.Emulator;
import emulator.Settings;
import emulator.Utils;
import emulator.debug.Profiler3D;
import emulator.graphics2D.awt.Graphics2DAWT;
import emulator.graphics2D.swt.Graphics2DSWT;
import emulator.graphics3D.G3DUtils;
import emulator.graphics3D.IGraphics3D;
import emulator.graphics3D.Transform3D;
import emulator.graphics3D.Vector4f;
import emulator.graphics3D.egl.GLConfiguration;
import emulator.graphics3D.m3g.*;
import emulator.ui.swt.SWTFrontend;
import emulator.ui.swt.EmulatorScreen;
import org.eclipse.swt.events.ControlEvent;
import org.eclipse.swt.events.ControlListener;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.*;

import javax.microedition.lcdui.Graphics;
import javax.microedition.m3g.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_MULTISAMPLE;

public final class Emulator3D implements IGraphics3D {

	private static Emulator3D instance;
	private final LWJGLUtil memoryBuffers;
	private final RenderPipe renderPipe;
	private Object target;
	private boolean depthBufferEnabled;
	private int hints;
	private static int targetWidth;
	private static int targetHeight;
	/**
	 * Size of the underlying GL drawable (glCanvas / glfw window).
	 * <p>
	 * This is deliberately decoupled from the target size and only ever grows.
	 * A render target is always placed in the <b>bottom-left</b> corner of the
	 * drawable, which is also GL's own origin, so the existing
	 * {@code targetHeight - y - h} viewport math stays correct no matter how
	 * much larger the drawable is.
	 * <p>
	 * Shrinking the drawable for every small render-to-texture target (portal
	 * views and similar) used to resize the window several times per frame.
	 * The resize is applied by another thread, while glViewport/glScissor/
	 * glReadPixels use the new size immediately, so the two could disagree
	 * within a single frame - visible as jitter and torn frames.
	 */
	private static int drawableWidth;
	private static int drawableHeight;
	private static ByteBuffer buffer;
	/** Scratch buffers for the Image2D readback, reused between frames. */
	private static byte[] readbackRGBA;
	private static byte[] readbackRGB;
	private static BufferedImage awtBufferImage;
	private static ImageData swtBufferImage;
	public static final PaletteData swtPalleteData = new PaletteData(-16777216, 16711680, '\uff00');
	private static final Hashtable properties = new Hashtable();
	private float depthRangeNear;
	private float depthRangeFar;
	private int viewportX;
	private int viewportY;
	private int viewportWidth;
	private int viewportHeight;

	private static final Vector<Integer> usedGLTextures = new Vector();
	private static final Vector<Integer> unusedGLTextures = new Vector();

	public static final int MaxViewportWidth = 2048;
	public static final int MaxViewportHeight = 2048;
	public static final int MaxViewportDimension = 2048;
	public static final int NumTextureUnits = 10;
	public static final int MaxTextureDimension = 2048;
	public static final int MaxSpriteCropDimension = 1024;
	public static final int MaxLights = 8;
	public static final int MaxTransformsPerVertex = 4;
	private boolean exiting;
	private final Map<Integer, Image2D> texturesTable = new WeakHashMap<Integer, Image2D>();

	private boolean flipImage;

	private static Canvas glCanvas;
	private static GLCapabilities capabilities;

	private static long window;
	private boolean initialized;
	private boolean egl;

	private static boolean threadBound;
	private ExecutorService executorService;
	private Thread executorThread;
	private boolean useM3gThread;

	private Emulator3D() {
		instance = this;
		properties.put("supportAntialiasing", Boolean.TRUE);
		properties.put("supportTrueColor", Boolean.TRUE);
		properties.put("supportDithering", Boolean.TRUE);
		properties.put("supportMipmapping", Boolean.TRUE);
		properties.put("supportPerspectiveCorrection", Boolean.TRUE);
		properties.put("supportLocalCameraLighting", Boolean.TRUE);
		properties.put("maxLights", new Integer(MaxLights));
		properties.put("maxViewportWidth", new Integer(MaxViewportWidth));
		properties.put("maxViewportHeight", new Integer(MaxViewportHeight));
		properties.put("maxViewportDimension", new Integer(Math.min(MaxViewportDimension, MaxViewportHeight)));
		properties.put("maxTextureDimension", new Integer(MaxTextureDimension));
		properties.put("maxSpriteCropDimension", new Integer(MaxSpriteCropDimension));
		properties.put("maxTransformsPerVertex", new Integer(MaxTransformsPerVertex));
		properties.put("numTextureUnits", new Integer(NumTextureUnits));
		if (!Settings.hideEmulation) {
			properties.put("coreID", "@KEmulator LWJ-OpenGL-M3G @liang.wu");
			properties.put("version", "nnmod " + Emulator.version + (Emulator.revision.length() != 0 ? " (git: " + Emulator.revision + ")" : ""));
		}

		memoryBuffers = new LWJGLUtil();
		renderPipe = new RenderPipe();
	}

	public static Emulator3D getInstance() {
		if (instance == null) {
			instance = new Emulator3D();
		}

		return instance;
	}

	public void start() {
		if (executorService != null) return;
		useM3gThread = AppSettings.m3gThread;
		executorService = Executors.newSingleThreadExecutor((r) -> {
			Thread t = new Thread(r, "KEmulator-M3G");
			t.setPriority(5);
			return executorThread = t;
		});
	}

	public void bindTarget(Object target) {
		bindTarget(target, false);
	}

	public synchronized final void bindTarget(Object target, boolean forceWindow) {
		if (exiting) {
			// Infinite lock instead just throwing an exception
			try {
				wait();
			} catch (InterruptedException ignored) {
			}
			throw new IllegalStateException("exiting");
		}
		this.egl = forceWindow;
		Profiler3D.bindTargetCallCount++;

		int w;
		int h;

		if (target instanceof Graphics) {
			this.target = target;
			w = ((Graphics) this.target).getImage().getWidth();
			h = ((Graphics) this.target).getImage().getHeight();
		} else {
			if (!(target instanceof Image2D)) {
				throw new IllegalArgumentException();
			}

			this.target = target;
			w = ((Image2D) this.target).getWidth();
			h = ((Image2D) this.target).getHeight();
		}

		start();

		if (!threadBound || !useM3gThread) {
			threadBound = true;
			sync(() -> {
				try {
					bindM3GThread(w, h, egl);
				} catch (Exception e) {
					throw new M3GException(e);
				}
			});
		}

		try {
			if (targetWidth != w || targetHeight != h) {
				if (Settings.g2d == 1) {
					awtBufferImage = new BufferedImage(w, h, 4);
				} else {
					swtBufferImage = new ImageData(w, h, 32, swtPalleteData);
				}
				buffer = BufferUtils.createByteBuffer(w * h * 4);
				targetWidth = w;
				targetHeight = h;
			}

			// The drawable only ever grows; a smaller target is rendered into its
			// bottom-left corner instead of shrinking the window. In practice the
			// full-screen frame is bound every frame, so after the first frame no
			// render-to-texture target can trigger a resize at all.
			//
			// NOTE: this must stay asynchronous. bindTarget() is synchronized, and
			// the SWT thread can call into it while painting; blocking here on the
			// SWT thread (syncExec) while holding the monitor deadlocks the M3G
			// thread against the UI thread.
			if (drawableWidth < w || drawableHeight < h) {
				final int dw = drawableWidth = Math.max(drawableWidth, w);
				final int dh = drawableHeight = Math.max(drawableHeight, h);
				if (glCanvas != null) {
					if (glCanvas.getDisplay() == Display.getCurrent()) {
						glCanvas.setSize(dw, dh);
						glCanvas.setVisible(false);
					} else {
						glCanvas.getDisplay().asyncExec(() -> {
							if (glCanvas == null || glCanvas.isDisposed()) return;
							glCanvas.setSize(dw, dh);
							glCanvas.setVisible(false);
						});
					}
				} else {
					async(() -> glfwSetWindowSize(window, dw, dh));
				}
			}

			async(() -> {
				GL11.glEnable(GL_SCISSOR_TEST);
				GL11.glEnable(GL_NORMALIZE);
				GL11.glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
				if (AppSettings.m3gFlushImmediately)
					swapBuffers();
			});
		} catch (Exception e) {
			e.printStackTrace();
			this.target = null;
			throw new IllegalArgumentException();
		}
	}

	private void getCapabilities() {
		if (capabilities == null) {
			capabilities = GL.createCapabilities();
//			GLConfiguration.OES_draw_texture = false;
//			GLConfiguration.OES_matrix_pallete = capabilities.GL_ARB_matrix_palette;
//			GLConfiguration.OES_texture_cube_map = capabilities.GL_ARB_texture_cube_map;
			GLConfiguration.OES_blend_subtract = capabilities.OpenGL14 /*|| capabilities.GL_EXT_blend_subtract*/;
			GLConfiguration.OES_blend_func_separate = capabilities.OpenGL14 /*|| capabilities.GL_EXT_blend_func_separate*/;
			GLConfiguration.OES_blend_equations_separate = capabilities.OpenGL20 /*|| capabilities.GL_EXT_blend_equation_separate*/;
			GLConfiguration.OES_framebuffer_object = capabilities.OpenGL30 /* || capabilities.GL_EXT_framebuffer_object*/;
			return;
		}
		try {
			capabilities = GL.getCapabilities();
		} catch (Exception e) {
			capabilities = GL.createCapabilities();
		}
	}

	public synchronized void releaseTarget() {
		Profiler3D.releaseTargetCallCount++;

		if (!egl) {
			sync(() -> {
				GL11.glFinish();
				if (!AppSettings.m3gFlushImmediately)
					swapBuffers();

				while (!unusedGLTextures.isEmpty())
					releaseTexture(unusedGLTextures.get(0));

				if (exiting) {
					while (!usedGLTextures.isEmpty())
						releaseTexture(usedGLTextures.get(0));
				}
			});
		}

		if (!useM3gThread) {
			releaseContext();
		}

		this.target = null;
	}

	public static boolean useGL11() {
		return !capabilities.OpenGL12;
	}

	private void releaseContext() {
		if (window != 0) {
			glfwMakeContextCurrent(0);
			return;
		}
		try {
			GLCanvasUtil.releaseContext(glCanvas);
		} catch (Exception ignored) {
		}
	}

	public void swapBuffers() {
		swapBuffers(flipImage, 0, 0, targetWidth, targetHeight);
	}

	public final void swapBuffers(boolean flip, int x, int y, int width, int height) {
		sync(() -> {
			Profiler3D.LWJGL_buffersSwapCount++;

//		if (window != 0) {
//			glfwSwapBuffers(window);
//			glfwPollEvents();
//		} else if (glCanvas != null) {
//			GLCanvasUtil.swapBuffers(glCanvas);
//		}

			if (this.target != null) {
				if (this.target instanceof Image2D) {
					Image2D targetImage = (Image2D) this.target;
					// Read back only as much as the target actually holds. The
					// drawable may be larger than the target, and GL reads from
					// its bottom-left corner, which is exactly where we render.
					int rw = Math.min(width, targetImage.getWidth());
					int rh = Math.min(height, targetImage.getHeight());

					buffer.rewind();
					GL11.glReadPixels(x, y, rw, rh, GL_RGBA, GL_UNSIGNED_BYTE, buffer);

					int w = rw << 2;
					int rgbaLen = w * rh;
					if (readbackRGBA == null || readbackRGBA.length < rgbaLen)
						readbackRGBA = new byte[rgbaLen];
					byte[] rgba = readbackRGBA;
					// GL returns bottom-up rows, Image2D expects top-down
					int off = rgbaLen - w;

					for (int i = rh; i > 0; --i) {
						buffer.get(rgba, off, w);
						off -= w;
					}

					if (targetImage.getFormat() == Image2D.RGBA) {
						targetImage.set(0, 0, rw, rh, rgba);
					} else {
						int rgbLen = rw * rh * 3;
						if (readbackRGB == null || readbackRGB.length < rgbLen)
							readbackRGB = new byte[rgbLen];
						byte[] data = readbackRGB;

						for (int s = 0, d = 0; d < rgbLen; s += 4) {
							data[d++] = rgba[s];
							data[d++] = rgba[s + 1];
							data[d++] = rgba[s + 2];
						}

						targetImage.set(0, 0, rw, rh, data);
					}
				} else {
					Graphics target = (Graphics) this.target;
					int tx = target.getTranslateX();
					int ty = target.getTranslateY();
					target.translate(-tx, -ty);
					if (Settings.g2d == 0) {
						buffer.rewind();
						GL11.glReadPixels(x, y, width, height, GL_RGBA, GL_UNSIGNED_BYTE, buffer);

						for (int yy = 0; yy < height; yy++) {
							int yWrite = swtBufferImage.height - 1 - yy;
							int writePos = yWrite * swtBufferImage.width * 4;
							int readPos = yy * width * 4;

							buffer.position(readPos);
							buffer.get(swtBufferImage.data, writePos, width * 4);
						}

						Image frameImage = new Image(null, swtBufferImage);
						((Graphics2DSWT) (target._getImpl())).gc().drawImage(
								frameImage,
								0, 0, width, height,
								x, y, width, height
						);
						frameImage.dispose();
					} else {
						buffer.rewind();
						GL11.glReadPixels(x, y, width, height, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
						int[] data = ((DataBufferInt) awtBufferImage.getRaster().getDataBuffer()).getData();
						IntBuffer ib = buffer.asIntBuffer();

						for (int yy = 0; yy < height; yy++) {
							int yWrite = yy;
							if (!flip) yWrite = awtBufferImage.getHeight() - 1 - yWrite;

							int writePos = yWrite * awtBufferImage.getWidth();
							int readPos = yy * width;

							ib.position(readPos);
							ib.get(data, writePos, width);
						}

						((Graphics2DAWT) (target._getImpl())).g().drawImage(
								awtBufferImage,
								x, y, x + width, y + height,
								0, 0, width, height,
								null
						);
					}
					target.translate(tx, ty);
				}
			}
		});
	}

	public final void enableDepthBuffer(boolean enabled) {
		depthBufferEnabled = enabled;
	}

	public final boolean isDepthBufferEnabled() {
		return depthBufferEnabled;
	}

	public final void setHints(int hints) {
		this.hints = hints;

		if (target != null) {
			async(this::setHintsInternal);
		}
	}

	private void setHintsInternal() {
		boolean aa = (hints & Graphics3D.ANTIALIAS) != 0;

		if (AppSettings.m3gAA == AppSettings.AA_OFF) aa = false;
		else if (AppSettings.m3gAA == AppSettings.AA_ON) aa = true;

		if (aa) {
			GL11.glEnable(GL_POINT_SMOOTH);
			GL11.glEnable(GL_LINE_SMOOTH);
			GL11.glEnable(GL_POLYGON_SMOOTH);
			if (!useGL11())
				GL11.glEnable(GL_MULTISAMPLE);
		} else {
			GL11.glDisable(GL_POINT_SMOOTH);
			GL11.glDisable(GL_LINE_SMOOTH);
			GL11.glDisable(GL_POLYGON_SMOOTH);
			if (!useGL11())
				GL11.glDisable(GL_MULTISAMPLE);
		}

		if ((hints & Graphics3D.DITHER) != 0) {
			GL11.glEnable(GL_DITHER);
		} else {
			GL11.glDisable(GL_DITHER);
		}
	}

	public final int getHints() {
		return hints;
	}

	public final Hashtable getProperties() {
		return properties;
	}

	public final void setDepthRange(float near, float far) {
		depthRangeNear = near;
		depthRangeFar = far;
	}

	private void setupDepth() {
		async(() -> GL11.glDepthRange(depthRangeNear, depthRangeFar));
	}

	public final void setViewport(int x, int y, int w, int h) {
		viewportX = x;
		viewportY = y;
		viewportWidth = w;
		viewportHeight = h;
	}

	private void setupViewport() {
		async(() -> {
			GL11.glViewport(viewportX, targetHeight - viewportY - viewportHeight, viewportWidth, viewportHeight);
			GL11.glScissor(viewportX, targetHeight - viewportY - viewportHeight, viewportWidth, viewportHeight);
		});
	}

	public final void clearBackgound(Object bgObj) {
		sync(() -> {
			Background bg = (Background) bgObj;

			setupViewport();
			setupDepth();

			GL11.glClearDepth(1);
			GL11.glDepthMask(true);
			GL11.glColorMask(true, true, true, true);

			int bgColor = bg != null && !AppSettings.xrayView ? bg.getColor() : 0;
			GL11.glClearColor(
					G3DUtils.getFloatColor(bgColor, 16),
					G3DUtils.getFloatColor(bgColor, 8),
					G3DUtils.getFloatColor(bgColor, 0),
					G3DUtils.getFloatColor(bgColor, 24)
			);

			if (bg != null && !AppSettings.xrayView) {
				int colorClear = bg.isColorClearEnabled() ? GL_COLOR_BUFFER_BIT : 0;
				int depthClear = depthBufferEnabled && bg.isDepthClearEnabled() ? GL_DEPTH_BUFFER_BIT : 0;
				GL11.glClear(colorClear | depthClear);

				drawBackgroundImage(bg);
			} else {
				GL11.glClear(GL_COLOR_BUFFER_BIT | (depthBufferEnabled ? GL_DEPTH_BUFFER_BIT : 0));
			}
			if (AppSettings.m3gFlushImmediately)
				swapBuffers();
		});
	}

	private void drawBackgroundImage(Background bg) {
		if (bg == null || bg.getImage() == null || bg.getCropWidth() <= 0 || bg.getCropHeight() <= 0) return;

		GL11.glDisable(GL_LIGHTING);
		GL11.glDisable(GL_FOG);
		GL11.glDisable(GL_ALPHA_TEST);
		GL11.glDisable(GL_BLEND);

		GL11.glDepthFunc(GL_ALWAYS);
		GL11.glDepthMask(false);

		GL11.glMatrixMode(GL_PROJECTION);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();

		GL11.glMatrixMode(GL_MODELVIEW);
		GL11.glPushMatrix();
		GL11.glLoadIdentity();

		int imgGlFormat = bg.getImage().getFormat() == Image2D.RGB ? GL_RGB : GL_RGBA;
		int imgW = bg.getImage().getWidth();
		int imgH = bg.getImage().getHeight();

		float viewportW = viewportWidth;
		float viewportH = viewportHeight;

		float imgScaleX = viewportW / bg.getCropWidth();
		float imgScaleY = viewportH / bg.getCropHeight();

		//TODO: understand what's going on here
		float drawX = -viewportW * bg.getCropX() / bg.getCropWidth() - viewportW / 2;
		float drawY = viewportH * bg.getCropY() / bg.getCropHeight() + viewportH / 2;

		float offsetX = imgScaleX * imgW;
		float offsetY = imgScaleY * imgH;

		int repeatsX = 1;
		if (bg.getImageModeX() == Background.REPEAT) {
			if ((drawX %= offsetX) > 0) {
				drawX -= offsetX;
			}

			repeatsX = (int) (2.5f + viewportW / offsetX);
			drawX -= (float) (repeatsX / 2) * offsetX;
		}

		int repeatsY = 1;
		if (bg.getImageModeY() == Background.REPEAT) {
			drawY %= offsetY;
			repeatsY = (int) (2.5f + viewportH / offsetY);
			drawY += (float) (repeatsY / 2) * offsetY;
		}

		GL11.glPixelStorei(GL_UNPACK_ROW_LENGTH, imgW);
		GL11.glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
		GL11.glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);

		GL11.glPixelZoom(imgScaleX, -imgScaleY);
		ByteBuffer imgBuffer = memoryBuffers.getImageBuffer(bg.getImage()._getImageData());
//		ByteBuffer imgBuffer = bg.getImage().getBuffer();

		for (int y = 0; y < repeatsY; y++) {
			for (int x = 0; x < repeatsX; x++) {
				GL11.glRasterPos4f(0, 0, 0, 1);
				GL11.glBitmap(0, 0, 0, 0, drawX + x * offsetX, drawY - y * offsetY, imgBuffer);
				GL11.glDrawPixels(imgW, imgH, imgGlFormat, GL_UNSIGNED_BYTE, imgBuffer);
			}
		}

		GL11.glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);

		GL11.glPopMatrix();
		GL11.glMatrixMode(GL_PROJECTION);
		GL11.glPopMatrix();
	}

	private void setupCamera() {
		if (CameraCache.camera != null) {
			Transform tmpMat = new Transform();

			CameraCache.camera.getProjection(tmpMat);
			tmpMat.transpose();
			GL11.glMatrixMode(GL_PROJECTION);
			GL11.glLoadMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) tmpMat.getImpl()).m_matrix));

			tmpMat.set(CameraCache.invCam);
			tmpMat.transpose();
			GL11.glMatrixMode(GL_MODELVIEW);
			GL11.glLoadMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) tmpMat.getImpl()).m_matrix));
		}
	}

	private void setupLights(Vector lights, Vector lightMats, int scope) {
		for (int i = 0; i < MaxLights; ++i) {
			GL11.glDisable(GL_LIGHT0 + i);
		}

		GL11.glLightModelfv(GL_LIGHT_MODEL_AMBIENT, memoryBuffers.getFloatBuffer(new float[] {0, 0, 0, 1}));

		if (!useGL11() && capabilities.GL_ARB_color_buffer_float) {
			ARBColorBufferFloat.glClampColorARB(
					ARBColorBufferFloat.GL_CLAMP_VERTEX_COLOR_ARB,
					AppSettings.m3gDisableLightClamp ? GL_FALSE : GL_TRUE
			);
		}

		int usedLights = 0;
		Transform tmpMat = new Transform();

		for (int i = 0; i < lights.size() && usedLights < MaxLights; ++i) {
			Light light = (Light) lights.get(i);

			if (light == null || (light.getScope() & scope) == 0 || !renderPipe.isVisible(light)) {
				continue;
			}

			Transform lightMat = (Transform) lightMats.get(i);

			if (lightMat != null) {
				tmpMat.set(lightMat);
			} else {
				tmpMat.setIdentity();
			}
			tmpMat.transpose();

			GL11.glPushMatrix();
			GL11.glMatrixMode(GL_MODELVIEW);
			GL11.glMultMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) tmpMat.getImpl()).m_matrix));

			int lightId = GL_LIGHT0 + usedLights;
			usedLights++;

			float[] lightColor = new float[]{0, 0, 0, 1}; //rgba

			//Set default light preferences?
			GL11.glLightfv(lightId, GL_AMBIENT, memoryBuffers.getFloatBuffer(lightColor));
			GL11.glLightfv(lightId, GL_DIFFUSE, memoryBuffers.getFloatBuffer(lightColor));
			GL11.glLightfv(lightId, GL_SPECULAR, memoryBuffers.getFloatBuffer(lightColor));

			GL11.glLightf(lightId, GL_CONSTANT_ATTENUATION, 1.0F);
			GL11.glLightf(lightId, GL_LINEAR_ATTENUATION, 0.0F);
			GL11.glLightf(lightId, GL_QUADRATIC_ATTENUATION, 0.0F);
			GL11.glLightf(lightId, GL_SPOT_CUTOFF, 180.0F);
			GL11.glLightf(lightId, GL_SPOT_EXPONENT, 0.0F);

			float[] tmpLightPos;
			if (light.getMode() == Light.DIRECTIONAL) {
				tmpLightPos = LightsCache.POSITIVE_Z_AXIS; //light direction!
			} else {
				tmpLightPos = LightsCache.LOCAL_ORIGIN;
			}

			GL11.glLightfv(lightId, GL_POSITION, memoryBuffers.getFloatBuffer(tmpLightPos));

			G3DUtils.fillFloatColor(lightColor, light.getColor());
			float lightIntensity = light.getIntensity();
			lightColor[0] *= lightIntensity;
			lightColor[1] *= lightIntensity;
			lightColor[2] *= lightIntensity;
			lightColor[3] = 1.0F;

			int lightMode = light.getMode();

			if (lightMode == Light.AMBIENT) {
				GL11.glLightfv(lightId, GL_AMBIENT, memoryBuffers.getFloatBuffer(lightColor));
			} else {
				GL11.glLightfv(lightId, GL_DIFFUSE, memoryBuffers.getFloatBuffer(lightColor));
				GL11.glLightfv(lightId, GL_SPECULAR, memoryBuffers.getFloatBuffer(lightColor));
			}

			if (lightMode == Light.SPOT) {
				GL11.glLightfv(lightId, GL_SPOT_DIRECTION, memoryBuffers.getFloatBuffer(LightsCache.NEGATIVE_Z_AXIS));
				GL11.glLightf(lightId, GL_SPOT_CUTOFF, light.getSpotAngle());
				GL11.glLightf(lightId, GL_SPOT_EXPONENT, light.getSpotExponent());
			}

			if (lightMode == Light.SPOT || lightMode == Light.OMNI) {
				GL11.glLightf(lightId, GL_CONSTANT_ATTENUATION, light.getConstantAttenuation());
				GL11.glLightf(lightId, GL_LINEAR_ATTENUATION, light.getLinearAttenuation());
				GL11.glLightf(lightId, GL_QUADRATIC_ATTENUATION, light.getQuadraticAttenuation());
			}

			GL11.glEnable(lightId);
			GL11.glPopMatrix();
		}
	}

	public final void render(VertexBuffer vb, IndexBuffer ib, Appearance ap, Transform trans, int scope) {
		sync(() -> {
			renderVertex(vb, ib, ap, trans, scope, 1.0F);
		});
	}

	private void renderVertex(VertexBuffer vb, IndexBuffer ib, Appearance ap, Transform trans, int scope, float alphaFactor) {
		if ((CameraCache.camera.getScope() & scope) != 0) {
			setupViewport();
			setupDepth();
			setupCamera();
			setupLights(LightsCache.m_lights, LightsCache.m_lightsTransform, scope);

			if (trans != null) {
				Transform tmpMat = new Transform();
				tmpMat.set(trans);
				tmpMat.transpose();
				GL11.glMultMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) tmpMat.getImpl()).m_matrix));
			}

			setupAppearance(ap, false);
			draw(vb, ib, ap, alphaFactor);
		}
	}

	private void setupAppearance(Appearance ap, boolean spriteMode) {
		if (!spriteMode) {
			setupPolygonMode(ap.getPolygonMode());
		}

		setupCompositingMode(ap.getCompositingMode());
		if (!spriteMode) {
			setupMaterial(ap.getMaterial());
		}

		setupFog(ap.getFog());
	}

	private void setupPolygonMode(PolygonMode pm) {
		if (pm == null) {
			pm = new PolygonMode();
		}

		GL11.glPolygonMode(GL_FRONT_AND_BACK, AppSettings.xrayView ? GL_LINE : GL_FILL);

		int culling = pm.getCulling();
		if (culling == PolygonMode.CULL_NONE) {
			GL11.glDisable(GL_CULL_FACE);
		} else {
			GL11.glEnable(GL_CULL_FACE);
			GL11.glCullFace(culling == PolygonMode.CULL_FRONT ? GL_FRONT : GL_BACK);
		}

		GL11.glShadeModel(pm.getShading() == PolygonMode.SHADE_FLAT ? GL_FLAT : GL_SMOOTH);
		GL11.glFrontFace(pm.getWinding() == PolygonMode.WINDING_CW ? GL_CW : GL_CCW);
		GL11.glLightModelf(GL_LIGHT_MODEL_TWO_SIDE, pm.isTwoSidedLightingEnabled() ? 1.0F : 0.0F);
		GL11.glLightModelf(GL_LIGHT_MODEL_LOCAL_VIEWER, pm.isLocalCameraLightingEnabled() ? 1.0F : 0.0F);
		GL11.glLightModelfv(GL_LIGHT_MODEL_AMBIENT, memoryBuffers.getFloatBuffer(new float[] {0, 0, 0, 1}));

		boolean persCorrect = pm.isPerspectiveCorrectionEnabled();
		if (AppSettings.m3gForcePerspectiveCorrection) persCorrect = true;

		GL11.glHint(GL_PERSPECTIVE_CORRECTION_HINT, persCorrect ? GL_NICEST : GL_FASTEST);
	}

	private void setupCompositingMode(CompositingMode cm) {
		if (cm == null) {
			cm = new CompositingMode();
		}

		if (depthBufferEnabled) {
			GL11.glEnable(GL_DEPTH_TEST);
		} else {
			GL11.glDisable(GL_DEPTH_TEST);
		}

		GL11.glDepthMask(cm.isDepthWriteEnabled());
		GL11.glDepthFunc(cm.isDepthTestEnabled() ? GL_LEQUAL : GL_ALWAYS);
		GL11.glColorMask(cm.isColorWriteEnabled(), cm.isColorWriteEnabled(), cm.isColorWriteEnabled(), cm.isAlphaWriteEnabled());

		GL11.glAlphaFunc(GL_GEQUAL, cm.getAlphaThreshold());
		if (cm.getAlphaThreshold() == 0.0F) {
			GL11.glDisable(GL_ALPHA_TEST);
		} else {
			GL11.glEnable(GL_ALPHA_TEST);
		}

		if (cm.getBlending() == CompositingMode.REPLACE) {
			GL11.glDisable(GL_BLEND);
		} else {
			GL11.glEnable(GL_BLEND);
		}

		switch (cm.getBlending()) {
			case CompositingMode.ALPHA:
				GL11.glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
				break;
			case CompositingMode.ALPHA_ADD:
				GL11.glBlendFunc(GL_SRC_ALPHA, GL_ONE);
				break;
			case CompositingMode.MODULATE:
				GL11.glBlendFunc(GL_DST_COLOR, GL_ZERO);
				break;
			case CompositingMode.MODULATE_X2:
				GL11.glBlendFunc(GL_DST_COLOR, GL_SRC_COLOR);
				break;
			case CompositingMode.REPLACE:
				GL11.glBlendFunc(GL_ONE, GL_ZERO);
				break;
			default:
				break;
		}

		GL11.glPolygonOffset(cm.getDepthOffsetFactor(), cm.getDepthOffsetUnits());
		if (cm.getDepthOffsetFactor() == 0.0F && cm.getDepthOffsetUnits() == 0.0F) {
			GL11.glDisable(AppSettings.xrayView ? GL_POLYGON_OFFSET_LINE : GL_POLYGON_OFFSET_FILL);
		} else {
			GL11.glEnable(AppSettings.xrayView ? GL_POLYGON_OFFSET_LINE : GL_POLYGON_OFFSET_FILL);
		}
	}

	private void setupMaterial(Material mat) {
		if (mat != null) {
			GL11.glEnable(GL_LIGHTING);
			float[] tmpCol = new float[4];

			G3DUtils.fillFloatColor(tmpCol, mat.getColor(Material.AMBIENT));
			GL11.glMaterialfv(GL_FRONT_AND_BACK, GL_AMBIENT, memoryBuffers.getFloatBuffer(tmpCol));

			G3DUtils.fillFloatColor(tmpCol, mat.getColor(Material.DIFFUSE));
			GL11.glMaterialfv(GL_FRONT_AND_BACK, GL_DIFFUSE, memoryBuffers.getFloatBuffer(tmpCol));

			G3DUtils.fillFloatColor(tmpCol, mat.getColor(Material.EMISSIVE));
			GL11.glMaterialfv(GL_FRONT_AND_BACK, GL_EMISSION, memoryBuffers.getFloatBuffer(tmpCol));

			G3DUtils.fillFloatColor(tmpCol, mat.getColor(Material.SPECULAR));
			GL11.glMaterialfv(GL_FRONT_AND_BACK, GL_SPECULAR, memoryBuffers.getFloatBuffer(tmpCol));

			GL11.glMaterialf(GL_FRONT_AND_BACK, GL_SHININESS, mat.getShininess());

			if (mat.isVertexColorTrackingEnabled()) {
				GL11.glEnable(GL_COLOR_MATERIAL);
				GL11.glColorMaterial(GL_FRONT_AND_BACK, GL_AMBIENT_AND_DIFFUSE);
			} else {
				GL11.glDisable(GL_COLOR_MATERIAL);
			}
		} else {
			GL11.glDisable(GL_LIGHTING);
			GL11.glDisable(GL_COLOR_MATERIAL);
		}
	}

	private void setupFog(Fog fog) {
		if (fog != null && !AppSettings.xrayView) {
			GL11.glEnable(GL_FOG);
			GL11.glFogi(GL_FOG_MODE, fog.getMode() == Fog.LINEAR ? GL_LINEAR : GL_EXP);

			float[] fogColor = new float[4];
			G3DUtils.fillFloatColor(fogColor, fog.getColor());
			fogColor[3] = 1.0F;
			GL11.glFogfv(GL_FOG_COLOR, memoryBuffers.getFloatBuffer(fogColor));

			GL11.glFogf(GL_FOG_START, fog.getNearDistance());
			GL11.glFogf(GL_FOG_END, fog.getFarDistance());
			GL11.glFogf(GL_FOG_DENSITY, fog.getDensity());
		} else {
			GL11.glDisable(GL_FOG);
		}
	}

	private void draw(VertexBuffer vb, IndexBuffer indices, Appearance ap, float alphaFactor) {
		if (exiting) return;
		Profiler3D.LWJGL_drawCallCount++;

		VertexArray colors = vb.getColors();
		if (colors == null) {
			int col = vb.getDefaultColor();
			GL11.glColor4ub((byte) (col >> 16 & 255), (byte) (col >> 8 & 255), (byte) (col & 255), (byte) ((col >> 24 & 255) * alphaFactor));
			GL11.glDisableClientState(GL_COLOR_ARRAY);
		} else {
			GL11.glEnableClientState(GL_COLOR_ARRAY);
			if (colors.getComponentType() == 1) {
				byte[] colorsBArr = colors.getByteValues();
				GL11.glColorPointer(
						alphaFactor == 1.0F ? colors.getComponentCount() : 4,
						GL_UNSIGNED_BYTE,
						0,
						memoryBuffers.getColorBuffer(colorsBArr, alphaFactor, colors.getVertexCount())
				);
			}
		}

		VertexArray normals = vb.getNormals();
		if (normals != null && ap.getMaterial() != null) {
			GL11.glEnableClientState(GL_NORMAL_ARRAY);
//			glEnable(GL_NORMALIZE);
			if (normals.getComponentType() == 1) {
				GL11.glNormalPointer(GL_BYTE, 0, memoryBuffers.getNormalBuffer(normals.getByteValues()));
			} else {
				GL11.glNormalPointer(GL_SHORT, 0, memoryBuffers.getNormalBuffer(normals.getShortValues()));
			}
		} else {
			GL11.glDisableClientState(GL_NORMAL_ARRAY);
		}

		float[] scaleBias = new float[4];
		VertexArray positions = vb.getPositions(scaleBias);
		GL11.glEnableClientState(GL_VERTEX_ARRAY);
		if (positions.getComponentType() == 1) {
			byte[] posesBArr = positions.getByteValues();
			GL11.glVertexPointer(positions.getComponentCount(), GL_SHORT, 0, memoryBuffers.getVertexBuffer(posesBArr));
		} else {
			short[] posesSArr = positions.getShortValues();
			GL11.glVertexPointer(positions.getComponentCount(), GL_SHORT, 0, memoryBuffers.getVertexBuffer(posesSArr));
		}

		GL11.glMatrixMode(GL_MODELVIEW);
		GL11.glTranslatef(scaleBias[1], scaleBias[2], scaleBias[3]);
		GL11.glScalef(scaleBias[0], scaleBias[0], scaleBias[0]);

		TriangleStripArray triangleStripArray = (TriangleStripArray) indices;
		int stripCount = triangleStripArray.getStripCount();

		if (ap != null && !AppSettings.xrayView) {

			for (int i = 0; i < NumTextureUnits; ++i) {
				Texture2D texture2D = ap.getTexture(i);
				scaleBias[3] = 0.0F;
				VertexArray texCoords = vb.getTexCoords(i, scaleBias);

				if (texture2D == null || texCoords == null) continue;

				Image2D image2D = texture2D.getImage();

				if (!useGL11()) {
					GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
					GL13.glClientActiveTexture(GL13.GL_TEXTURE0 + i);
				}

				int id = image2D._getId();
				if (id == 0) {
					id = GL11.glGenTextures();
					image2D._setId(id);
					image2D._setLoaded(false);
					if (!usedGLTextures.contains(id))
						usedGLTextures.add(id);
					texturesTable.put(id, image2D);
				}

				GL11.glEnable(GL_TEXTURE_2D);
				GL11.glBindTexture(GL_TEXTURE_2D, id);

				int blendMode = 0;
				switch (texture2D.getBlending()) {
					case Texture2D.FUNC_ADD:
						blendMode = GL_ADD;
						break;
					case Texture2D.FUNC_BLEND:
						blendMode = GL_BLEND;
						break;
					case Texture2D.FUNC_DECAL:
						blendMode = GL_DECAL;
						break;
					case Texture2D.FUNC_MODULATE:
						blendMode = GL_MODULATE;
						break;
					case Texture2D.FUNC_REPLACE:
						blendMode = GL_REPLACE;
						break;
					default:
						break;
				}

				GL11.glTexEnvi(GL_TEXTURE_ENV, GL_TEXTURE_ENV_MODE, blendMode);

				float[] blendColor = new float[4];
				G3DUtils.fillFloatColor(blendColor, texture2D.getBlendColor());
				blendColor[3] = 1.0F;
				GL11.glTexEnvfv(GL_TEXTURE_ENV, GL_TEXTURE_ENV_COLOR, memoryBuffers.getFloatBuffer(blendColor));

				if (!image2D._isLoaded()) {
					image2D._setLoaded(true);

					Profiler3D.LWJGL_glTexImage2DCount++;

					short texFormat = GL_RGB;
					switch (image2D.getFormat()) {
						case Image2D.ALPHA:
							texFormat = GL_ALPHA;
							break;
						case Image2D.LUMINANCE:
							texFormat = GL_LUMINANCE;
							break;
						case Image2D.LUMINANCE_ALPHA:
							texFormat = GL_LUMINANCE_ALPHA;
							break;
						case Image2D.RGB:
							texFormat = GL_RGB;
							break;
						case Image2D.RGBA:
							texFormat = GL_RGBA;
					}

					if (!useGL11() && capabilities.OpenGL14)
						GL11.glTexParameteri(GL_TEXTURE_2D, GL14.GL_GENERATE_MIPMAP, GL_TRUE);

					GL11.glTexImage2D(GL_TEXTURE_2D, 0,
							texFormat, image2D.getWidth(), image2D.getHeight(), 0,
							texFormat, GL_UNSIGNED_BYTE,
							memoryBuffers.getImageBuffer(image2D._getImageData())
//							image2D.getBuffer()
					);
				}

				GL11.glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S,
						texture2D.getWrappingS() == Texture2D.WRAP_CLAMP && !useGL11() ? GL_CLAMP_TO_EDGE : GL_REPEAT
				);
				GL11.glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T,
						texture2D.getWrappingT() == Texture2D.WRAP_CLAMP && !useGL11() ? GL_CLAMP_TO_EDGE : GL_REPEAT
				);

				int levelFilter = texture2D.getLevelFilter();
				int imageFilter = texture2D.getImageFilter();

				if (useGL11() || AppSettings.m3gMipmapping == AppSettings.MIP_OFF) {
					levelFilter = Texture2D.FILTER_BASE_LEVEL;
					if (!useGL11()) glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, 1);
				} else if (AppSettings.m3gMipmapping == AppSettings.MIP_LINEAR) {
					levelFilter = Texture2D.FILTER_NEAREST;
					glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, 1);
				} else if (AppSettings.m3gMipmapping == AppSettings.MIP_TRILINEAR) {
					levelFilter = Texture2D.FILTER_LINEAR;
					glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, 1);
				} else if (AppSettings.m3gMipmapping >= AppSettings.MIP_ANISO_2) {
					levelFilter = Texture2D.FILTER_LINEAR;
					glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, 2 << (AppSettings.m3gMipmapping - AppSettings.MIP_ANISO_2));
				}

				if (AppSettings.m3gTexFilter == AppSettings.TEX_FILTER_NEAREST) {
					imageFilter = Texture2D.FILTER_NEAREST;
				} else if (AppSettings.m3gTexFilter == AppSettings.TEX_FILTER_LINEAR) {
					imageFilter = Texture2D.FILTER_LINEAR;
				}

				int magFilter = 0, minFilter = 0;

				if (imageFilter == Texture2D.FILTER_NEAREST) {
					minFilter = magFilter = GL_NEAREST;

					if (levelFilter == Texture2D.FILTER_NEAREST) minFilter = GL_NEAREST_MIPMAP_NEAREST;
					else if (levelFilter == Texture2D.FILTER_LINEAR) minFilter = GL_NEAREST_MIPMAP_LINEAR;
				} else if (imageFilter == Texture2D.FILTER_LINEAR) {
					minFilter = magFilter = GL_LINEAR;

					if (levelFilter == Texture2D.FILTER_NEAREST) minFilter = GL_LINEAR_MIPMAP_NEAREST;
					else if (levelFilter == Texture2D.FILTER_LINEAR) minFilter = GL_LINEAR_MIPMAP_LINEAR;
				}

				GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter);
				GL11.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, magFilter);
				GL11.glEnableClientState(GL_TEXTURE_COORD_ARRAY);

				ShortBuffer texCoordBuffer;
				if (texCoords.getComponentType() == 1) {
					texCoordBuffer = memoryBuffers.getTexCoordBuffer(texCoords.getByteValues(), i);
				} else {
					texCoordBuffer = memoryBuffers.getTexCoordBuffer(texCoords.getShortValues(), i);
				}
				GL11.glTexCoordPointer(texCoords.getComponentCount(), GL_SHORT, 0, texCoordBuffer);


				Transform tmpMat = new Transform();
				texture2D.getCompositeTransform(tmpMat);
				tmpMat.transpose();

				GL11.glMatrixMode(GL_TEXTURE);
				GL11.glLoadMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) tmpMat.getImpl()).m_matrix));
				GL11.glTranslatef(scaleBias[1], scaleBias[2], scaleBias[3]);
				GL11.glScalef(scaleBias[0], scaleBias[0], scaleBias[0]);
			}
			Profiler3D.LWJGL_trianglesCount += triangleStripArray.profilerCount();
			GL11.glDrawElements(GL_TRIANGLE_STRIP, triangleStripArray.getBuffer());

			for (int i = 0; i < NumTextureUnits; ++i) {
				Texture2D tex = ap.getTexture(i);
				if (tex == null) continue;

				Image2D image2D = tex.getImage();

				if (image2D._getId() != 0) {
					if (!useGL11()) {
						GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
						GL13.glClientActiveTexture(GL13.GL_TEXTURE0 + i);
					}
					GL11.glBindTexture(GL_TEXTURE_2D, 0);
				}
			}
		} else {
			//xray
//			GL11.glDrawElements(GL_TRIANGLE_STRIP, triangleStripArray.getBuffer());
			int l = triangleStripArray.getStripCount();
			for (int i = 0; i < l; ++i) {
				GL11.glDrawElements(GL_TRIANGLE_STRIP, memoryBuffers.getElementsBuffer(triangleStripArray.getIndexStrip(i)));
			}
		}

		int err = GL11.glGetError();
		if (err != GL11.GL_NO_ERROR) {
			Emulator.getEmulator().getLogStream().println("GL Error: " + err);
		}
	}

	public synchronized void render(World world) {
		sync(() -> {
			Transform camTrans = new Transform();
			world.getActiveCamera().getTransformTo(world, camTrans);
			CameraCache.setCamera(world.getActiveCamera(), camTrans);

			clearBackgound(world.getBackground());
			LightsCache.addLightsFromWorld(world);
			renderPipe.pushRenderNode(world, null);

			renderPushedNodes();
		});
	}

	public synchronized void render(Node node, Transform transform) {
		sync(() -> {
			renderPipe.pushRenderNode(node, transform);
			renderPushedNodes();
		});
	}

	private void renderPushedNodes() {
		renderPipe.sortNodes(CameraCache.camera == null ? null : CameraCache.invCam);

		for (int i = 0; i < renderPipe.getSize(); i++) {
			RenderObject ro = renderPipe.getRenderObj(i);

			if (ro.node instanceof Mesh) {
				Mesh mesh = (Mesh) ro.node;
				IndexBuffer indices = mesh.getIndexBuffer(ro.submeshIndex);
				Appearance ap = mesh.getAppearance(ro.submeshIndex);

				if (indices != null && ap != null) {
					VertexBuffer vb = MeshMorph.getInstance().getMorphedVertexBuffer(mesh);
					renderVertex(vb, indices, ap, ro.trans, mesh.getScope(), ro.alphaFactor);
				}
			} else {
				renderSprite((Sprite3D) ro.node, ro.trans, ro.alphaFactor);
			}
		}

		renderPipe.clear();
		MeshMorph.getInstance().clearCache();
		if (AppSettings.m3gFlushImmediately)
			swapBuffers();
	}

	private void renderSprite(Sprite3D sprite, Transform transform, float alphaFactor) {
		Profiler3D.LWJGL_renderSpriteCount++;

		float[] origin = new float[]{0.0F, 0.0F, 0.0F, 1.0F};
		float[] unitX = new float[]{1.0F, 0.0F, 0.0F, 1.0F};
		float[] unitY = new float[]{0.0F, 1.0F, 0.0F, 1.0F};
		Transform modelView;
		(modelView = new Transform(CameraCache.invCam)).postMultiply(transform);
		Transform3D impl = (Transform3D) modelView.getImpl();
		impl.transform(origin);
		impl.transform(unitX);
		impl.transform(unitY);
		float[] center = new float[]{origin[0], origin[1], origin[2], origin[3]};
		Vector4f.mul(origin, 1.0F / origin[3]);
		Vector4f.mul(unitX, 1.0F / unitX[3]);
		Vector4f.mul(unitY, 1.0F / unitY[3]);
		Vector4f.sub(unitX, origin);
		Vector4f.sub(unitY, origin);
		float[] scaleX = new float[]{Vector4f.length(unitX), 0.0F, 0.0F, 0.0F};
		float[] scaleY = new float[]{0.0F, Vector4f.length(unitY), 0.0F, 0.0F};
		Vector4f.add(scaleX, center);
		Vector4f.add(scaleY, center);
		Transform projection = new Transform();
		CameraCache.camera.getProjection(projection);
		impl = (Transform3D) projection.getImpl();
		impl.transform(center);
		impl.transform(scaleX);
		impl.transform(scaleY);
		if (center[3] > 0.0F && -center[3] < center[2] && center[2] <= center[3]) {
			Vector4f.mul(center, 1.0F / center[3]);
			Vector4f.mul(scaleX, 1.0F / scaleX[3]);
			Vector4f.mul(scaleY, 1.0F / scaleY[3]);
			Vector4f.sub(scaleX, center);
			Vector4f.sub(scaleY, center);
			boolean scaled = sprite.isScaled();
			int[] crop;
			boolean flipX = (crop = new int[]{sprite.getCropX(), sprite.getCropY(), sprite.getCropWidth(), sprite.getCropHeight()})[2] < 0;
			boolean flipY = crop[3] < 0;
			crop[2] = Math.abs(crop[2]);
			crop[3] = Math.abs(crop[3]);
			float zoomX = 1.0F;
			float zoomY = 1.0F;
			float rasterOffsetX = (float) ((flipX ? crop[2] : -crop[2]) / 2);
			float rasterOffsetY = (float) ((flipY ? -crop[3] : crop[3]) / 2);
			float spriteWidth;
			float spriteHeight;
			if (!scaled) {
				if (flipX) {
					zoomX = -1.0F;
				}

				if (flipY) {
					zoomY = -1.0F;
				}

				spriteWidth = (float) crop[2];
				spriteHeight = (float) crop[3];
			} else {
				zoomX = Vector4f.length(scaleX) * (float) this.viewportWidth * 0.5F;
				zoomY = Vector4f.length(scaleY) * (float) this.viewportHeight * 0.5F;
				spriteWidth = zoomX;
				spriteHeight = zoomY;
				rasterOffsetX = -zoomX / 2.0F;
				rasterOffsetY = zoomY / 2.0F;
				if (flipX) {
					rasterOffsetX += zoomX;
				}

				if (flipY) {
					rasterOffsetY -= zoomY;
				}

				zoomX /= flipX ? -((float) crop[2]) : (float) crop[2];
				zoomY /= flipY ? -((float) crop[3]) : (float) crop[3];
			}

			int[] clippedCrop = new int[4];
			if (G3DUtils.intersectRectangle(crop[0], crop[1], crop[2], crop[3], 0, 0, sprite.getImage().getWidth(), sprite.getImage().getHeight(), clippedCrop)) {
				float rasterOffset;
				label96:
				{
					if (!flipX) {
						rasterOffset = rasterOffsetX - zoomX * (float) (crop[0] - clippedCrop[0]);
					} else {
						if (crop[0] <= 0) {
							break label96;
						}

						rasterOffset = rasterOffsetX + zoomX * (float) (crop[0] - clippedCrop[0]);
					}

					rasterOffsetX = rasterOffset;
				}

				label90:
				{
					if (!flipY) {
						rasterOffset = rasterOffsetY + zoomY * (float) (crop[1] - clippedCrop[1]);
					} else {
						if (crop[1] <= 0) {
							break label90;
						}

						rasterOffset = rasterOffsetY - zoomY * (float) (crop[1] - clippedCrop[1]);
					}

					rasterOffsetY = rasterOffset;
				}

				ByteBuffer pixels;
				short pixelFormat;
				label84:
				{
					Transform viewportScale;
					(viewportScale = new Transform()).postScale((float) this.viewportWidth / ((float) this.viewportWidth + spriteWidth), (float) this.viewportHeight / ((float) this.viewportHeight + spriteHeight), 1.0F);
					viewportScale.postMultiply(projection);
					projection.set(viewportScale);
					int extendedX = (int) ((float) this.viewportX - spriteWidth / 2.0F);
					int extendedY = (int) ((float) this.viewportY - spriteHeight / 2.0F);
					int extendedWidth = (int) ((float) this.viewportWidth + spriteWidth);
					int extendedHeight = (int) ((float) this.viewportHeight + spriteHeight);
					projection.transpose();
					modelView.transpose();
					GL11.glViewport(extendedX, targetHeight - extendedY - extendedHeight, extendedWidth, extendedHeight);
					GL11.glMatrixMode(GL_PROJECTION);
					GL11.glLoadMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) projection.getImpl()).m_matrix));
					GL11.glMatrixMode(GL_MODELVIEW);
					GL11.glLoadMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) modelView.getImpl()).m_matrix));
					GL11.glDisable(GL_LIGHTING);
//					pixels = sprite.getImage().getBuffer();
					pixels = memoryBuffers.getImageBuffer(sprite.getImage()._getImageData());
					GL11.glRasterPos4f(0.0F, 0.0F, 0.0F, 1.0F);
					GL11.glPixelStorei(GL_UNPACK_ROW_LENGTH, sprite.getImage().getWidth());
					GL11.glPixelStorei(GL_UNPACK_SKIP_ROWS, clippedCrop[1]);
					GL11.glPixelStorei(GL_UNPACK_SKIP_PIXELS, clippedCrop[0]);
					GL11.glBitmap(0, 0, 0.0F, 0.0F, rasterOffsetX, rasterOffsetY, pixels);
					GL11.glPixelZoom(zoomX, -zoomY);
					pixelFormat = GL_RGB;
					short format;
					switch (sprite.getImage().getFormat()) {
						case 96:
							format = GL_ALPHA;
							break;
						case 97:
							format = GL_LUMINANCE;
							break;
						case 98:
							format = GL_LUMINANCE_ALPHA;
							break;
						case 99:
							format = GL_RGB;
							break;
						case 100:
							format = GL_RGBA;
							break;
						default:
							break label84;
					}

					pixelFormat = format;
				}

				this.setupAppearance(sprite.getAppearance(), true);
				GL11.glColor4ub((byte) 255, (byte) 255, (byte) 255, (byte) (255 * alphaFactor));
				GL11.glDisableClientState(GL_COLOR_ARRAY);

				GL11.glDrawPixels(clippedCrop[2], clippedCrop[3], pixelFormat, GL_UNSIGNED_BYTE, pixels);
				GL11.glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
				GL11.glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
				GL11.glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
			}
		}
	}

	public final void v3bind(Graphics graphics) {
	}

	public final void v3release(Graphics graphics) {
	}

	public final void v3flush() {
	}

	public void finalizeTexture(Image2D image2D) {
		int id = image2D._getId();
		if (id == 0) return;

		if (usedGLTextures.contains(id))
			usedGLTextures.removeElement(id);

		if (!unusedGLTextures.contains(id))
			unusedGLTextures.add(id);

		image2D._setId(0);
	}

	public void releaseTextures() {
		while (!usedGLTextures.isEmpty()) releaseTexture(usedGLTextures.get(0));
		while (!unusedGLTextures.isEmpty()) releaseTexture(unusedGLTextures.get(0));
	}

	public static void exit() {
		if (instance == null)
			return;
		instance.dispose();
	}

	private void disposeGlCanvas() {
		if (glCanvas == null) return;
		glCanvas.getDisplay().syncExec(() -> {
			glCanvas.dispose();
			glCanvas = null;
		});
	}

	private void dispose() {
		exiting = true;
		if (initialized && useM3gThread) {
			sync(() -> {
				releaseTextures();
				releaseContext();
			});
		}
		disposeGlCanvas();
		if (window != 0) {
			glfwDestroyWindow(window);
		}
	}

	public void invalidateTexture(Image2D image2D) {
		image2D._setLoaded(false);
	}

	private void releaseTexture(int id) {
		GL11.glDeleteTextures(id);
		usedGLTextures.removeElement(id);
		unusedGLTextures.removeElement(id);
		if (texturesTable.containsKey(id)) {
			Image2D img = texturesTable.get(id);
			if (img != null)
				img._setId(0);
		}
		texturesTable.remove(id);
	}

	public void setFlipImage(boolean b) {
		flipImage = b;
	}

	private void bindM3GThread(int w, int h, boolean forceWindow) throws Exception {
		if (!initialized) {
			if (glCanvas != null) {
				disposeGlCanvas();
			}
			if (window != 0) {
				glfwDestroyWindow(window);
				window = 0;
			}
			if (exiting) return;
			// the drawable is (re)created below, so any cached size is stale
			drawableWidth = 0;
			drawableHeight = 0;
			int mode = Settings.m3gContextMode == 0 && (Utils.win || Utils.termux) ? 2 : Settings.m3gContextMode;
			if (!forceWindow && Settings.m3gContextMode != 3 && Emulator.getEmulator() instanceof SWTFrontend) {
				try {
					SWTFrontend.syncExec(() -> {
						try {
							Composite parent = ((EmulatorScreen) Emulator.getEmulator().getScreen()).getCanvas();
							glCanvas = GLCanvasUtil.initGLCanvas(parent, 0, mode);
							glCanvas.setSize(1, 1);
							glCanvas.setVisible(true);
						} catch (Throwable e) {
							e.printStackTrace();
							glCanvas = null;
						}
					});
				} catch (Throwable e) {
					e.printStackTrace();
					glCanvas = null;
				}
			}

			if (glCanvas != null) {
				try {
					GLCanvasUtil.makeCurrent(glCanvas);
					getCapabilities();

					glCanvas.getDisplay().syncExec(() -> glCanvas.addControlListener(new ControlListener() {
						public void controlMoved(ControlEvent controlEvent) {
						}

						public void controlResized(ControlEvent controlEvent) {
							if (drawableWidth == 0 || drawableHeight == 0) return;
							if (glCanvas == null || glCanvas.isDisposed()) return;
							glCanvas.setSize(drawableWidth, drawableHeight);
							glCanvas.setVisible(false);
						}
					}));
				} catch (Exception e) {
					e.printStackTrace();
					if (glCanvas != null) {
						disposeGlCanvas();
						glCanvas = null;
					}
				}
			}
			if (glCanvas == null) {
				if (window == 0) {
					Emulator.getEmulator().getLogStream().println("Creating invisible glfw window");
					if (!glfwInit())
						throw new Exception("glfwInit");
					GLFWErrorCallback.createPrint(System.err).set();

					glfwDefaultWindowHints();
					glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
					glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);

					window = glfwCreateWindow(w, h, "M3G", 0, 0);
					if (window == 0) {
						throw new Exception("Window creation failed (GLFW Error: " + glfwGetError(null) + ")");
					}
				}


				glfwMakeContextCurrent(window);
				int error = glfwGetError(null);
				if (error != 0) {
					Emulator.getEmulator().getLogStream().println("GLFW Error: " + error);
				}
				getCapabilities();
			}
			Emulator.getEmulator().getLogStream().println("GL Renderer: " + GL11.glGetString(GL_RENDERER) + " (" + GL11.glGetString(GL_VENDOR) + ")");
			initialized = true;
		} else {
			if (window != 0) {
				glfwMakeContextCurrent(window);
			} else {
				GLCanvasUtil.makeCurrent(glCanvas);
			}
			try {
				getCapabilities();
			} catch (Exception e) {
				Emulator.getEmulator().getLogStream().println("Failed to rebind OpenGL context, reinitializing it!");
				e.printStackTrace();
				initialized = false;

				releaseContext();
				unusedGLTextures.clear();
				usedGLTextures.clear();
				for (Image2D img : texturesTable.values()) {
					img._setId(0);
				}

				bindM3GThread(w, h, true);
			}
		}
	}

	// m3g thread

	public void sync(Runnable r) throws M3GException {
		if (Thread.currentThread() == executorThread || !useM3gThread) {
			try {
				r.run();
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new M3GException(e);
			}
			return;
		}

		try {
			executorService.submit(r).get();
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		} catch (ExecutionException e) {
			Throwable cause = e.getCause();
			if (cause instanceof RuntimeException) {
				throw (RuntimeException) cause;
			}
			throw new M3GException(cause);
		}
	}

	public void async(Runnable r) {
		if (Thread.currentThread() == executorThread || !useM3gThread) {
			r.run();
			return;
		}

		executorService.execute(r);
	}

	public static class M3GException extends RuntimeException {
		public M3GException(Throwable cause) {
			super(cause);
		}
	}
}
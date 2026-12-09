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

public final class Emulator3D extends Common3D implements IGraphics3D {

	public static final int MaxViewportWidth = 2048;
	public static final int MaxViewportHeight = 2048;
	public static final int MaxViewportDimension = 2048;
	public static final int MaxTextureDimension = 2048;
	public static final int MaxSpriteCropDimension = 1024;
	public static final int MaxTransformsPerVertex = 4;

	private static Emulator3D instance;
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

	private boolean flipImage;

	private static Canvas glCanvas;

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
		if (disposed) {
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

				releaseTextures(!disposed);
			});
		}

		if (!useM3gThread) {
			releaseContext();
		}

		this.target = null;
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

	protected void setupViewport() {
		async(() -> {
			GL11.glViewport(viewportX, targetHeight - viewportY - viewportHeight, viewportWidth, viewportHeight);
			GL11.glScissor(viewportX, targetHeight - viewportY - viewportHeight, viewportWidth, viewportHeight);
		});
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

	public final void v3bind(Graphics graphics) {
	}

	public final void v3release(Graphics graphics) {
	}

	public final void v3flush() {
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
		disposed = true;
		if (initialized && useM3gThread) {
			sync(() -> {
				releaseTextures(false);
				releaseContext();
			});
		}
		disposeGlCanvas();
		if (window != 0) {
			glfwDestroyWindow(window);
		}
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
			if (disposed) return;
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
				clearTexturesOnFail();

				bindM3GThread(w, h, true);
			}
		}
	}

	public Camera getCamera() {
		return CameraCache.camera;
	}

	public Transform getCameraTransform() {
		return CameraCache.invCam;
	}

	public Vector getLights() {
		return LightsCache.m_lights;
	}

	public Vector getLightsTransform() {
		return LightsCache.m_lightsTransform;
	}

	public boolean isXrayEnabled() {
		return AppSettings.xrayView;
	}

	public int getTargetHeight() {
		return targetHeight;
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
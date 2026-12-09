package emulator.graphics3D.lwjgl;

import emulator.AppSettings;
import emulator.Emulator;
import emulator.debug.Profiler3D;
import emulator.graphics3D.G3DUtils;
import emulator.graphics3D.Transform3D;
import emulator.graphics3D.Vector4f;
import emulator.graphics3D.m3g.*;
import emulator.graphics3D.view.M3GView3D;
import org.lwjgl.opengl.*;

import javax.microedition.m3g.*;
import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.util.Map;
import java.util.Vector;
import java.util.WeakHashMap;

import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL11.GL_ALPHA_TEST;
import static org.lwjgl.opengl.GL11.GL_ALWAYS;
import static org.lwjgl.opengl.GL11.GL_BLEND;
import static org.lwjgl.opengl.GL11.GL_FOG;
import static org.lwjgl.opengl.GL11.GL_RGB;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_UNPACK_ROW_LENGTH;
import static org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_PIXELS;
import static org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_ROWS;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;

public abstract class Common3D {

	public static final int NumTextureUnits = 10;
	public static final int MaxLights = 8;

	protected final LWJGLUtil memoryBuffers;
	protected final RenderPipe renderPipe;
	protected GLCapabilities capabilities;
	private final MeshMorph meshMorph;

	protected final Vector<Integer> usedGLTextures = new Vector();
	protected final Vector<Integer> unusedGLTextures = new Vector();
	protected final Map<Integer, Image2D> texturesTable = new WeakHashMap<>();

	protected boolean disposed;

	public Common3D() {
		memoryBuffers = new LWJGLUtil();
		renderPipe = new RenderPipe();
		meshMorph = new MeshMorph();
	}

	protected float depthRangeNear;
	protected float depthRangeFar;
	protected int viewportX;
	protected int viewportY;
	protected int viewportWidth;
	protected int viewportHeight;

	public final void setDepthRange(float near, float far) {
		depthRangeNear = near;
		depthRangeFar = far;
	}

	protected void setupDepth() {
		async(() -> GL11.glDepthRange(depthRangeNear, depthRangeFar));
	}

	public final void setViewport(int x, int y, int w, int h) {
		viewportX = x;
		viewportY = y;
		viewportWidth = w;
		viewportHeight = h;
	}

	protected abstract void setupViewport();

	public final void clearBackground(Object bgObj) {
		sync(() -> {
			Background bg = (Background) bgObj;

			setupViewport();
			setupDepth();

			GL11.glClearDepth(1);
			GL11.glDepthMask(true);
			GL11.glColorMask(true, true, true, true);

			int bgColor = bg != null && !isXrayEnabled() ? bg.getColor() : 0;
			GL11.glClearColor(
					G3DUtils.getFloatColor(bgColor, 16),
					G3DUtils.getFloatColor(bgColor, 8),
					G3DUtils.getFloatColor(bgColor, 0),
					G3DUtils.getFloatColor(bgColor, 24)
			);

			if (bg != null && !isXrayEnabled()) {
				int colorClear = bg.isColorClearEnabled() ? GL_COLOR_BUFFER_BIT : 0;
				int depthClear = isDepthBufferEnabled() && bg.isDepthClearEnabled() ? GL_DEPTH_BUFFER_BIT : 0;
				GL11.glClear(colorClear | depthClear);

				drawBackgroundImage(bg);
			} else {
				GL11.glClear(GL_COLOR_BUFFER_BIT | (isDepthBufferEnabled() ? GL_DEPTH_BUFFER_BIT : 0));
			}
			if (this instanceof Emulator3D && AppSettings.m3gFlushImmediately)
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

	protected void setupCamera() {
		Camera camera = getCamera();
		if (camera != null) {
			Transform tmpMat = new Transform();

			camera.getProjection(tmpMat);
			tmpMat.transpose();
			GL11.glMatrixMode(GL_PROJECTION);
			GL11.glLoadMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) tmpMat.getImpl()).m_matrix));

			tmpMat.set(getCameraTransform());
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
		if ((getCamera().getScope() & scope) != 0) {
			setupViewport();
			setupDepth();
			setupCamera();
			setupLights(getLights(), getLightsTransform(), scope);

			if (trans != null) {
				Transform modelTransform = new Transform();
				modelTransform.set(trans);
				modelTransform.transpose();
				GL11.glMultMatrixf(memoryBuffers.getFloatBuffer(((Transform3D) modelTransform.getImpl()).m_matrix));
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

		GL11.glPolygonMode(GL_FRONT_AND_BACK, isXrayEnabled() ? GL_LINE : GL_FILL);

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

		if (isDepthBufferEnabled()) {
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
			GL11.glDisable(isXrayEnabled() ? GL_POLYGON_OFFSET_LINE : GL_POLYGON_OFFSET_FILL);
		} else {
			GL11.glEnable(isXrayEnabled() ? GL_POLYGON_OFFSET_LINE : GL_POLYGON_OFFSET_FILL);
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
		if (fog != null && !isXrayEnabled()) {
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
		if (disposed) return;
		boolean view = this instanceof M3GView3D;
		if (!view) Profiler3D.LWJGL_drawCallCount++;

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

		if (ap != null && !isXrayEnabled()) {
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

				int id = image2D._getId(view);
				if (id == 0) {
					id = GL11.glGenTextures();
					image2D._setId(view, id);
					image2D._setLoaded(view, false);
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

				if (!image2D._isLoaded(view)) {
					image2D._setLoaded(view, true);

					if (!view) Profiler3D.LWJGL_glTexImage2DCount++;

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

					if (!view && !useGL11() && capabilities.OpenGL14)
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

				if (view || useGL11() || AppSettings.m3gMipmapping == AppSettings.MIP_OFF) {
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
			if (!view) Profiler3D.LWJGL_trianglesCount += triangleStripArray.profilerCount();
			GL11.glDrawElements(GL_TRIANGLE_STRIP, triangleStripArray.getBuffer());

			for (int i = 0; i < NumTextureUnits; ++i) {
				Texture2D tex = ap.getTexture(i);
				if (tex == null) continue;

				Image2D image2D = tex.getImage();

				if (image2D._getId(view) != 0) {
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
			Emulator.getEmulator().getLogStream().println((view ? "M3GView" : "M3G") + " GL Error: " + err);
		}
	}

	public synchronized void render(Node node, Transform transform) {
		sync(() -> {
			renderPipe.pushRenderNode(node, transform == null ? new Transform() :transform);
			renderPushedNodes();
		});
	}

	protected void renderPushedNodes() {
		renderPipe.sortNodes(getCamera() == null ? null : getCameraTransform());

		for (int i = 0; i < renderPipe.getSize(); i++) {
			RenderObject ro = renderPipe.getRenderObj(i);

			if (ro.node instanceof Mesh) {
				Mesh mesh = (Mesh) ro.node;
				IndexBuffer indices = mesh.getIndexBuffer(ro.submeshIndex);
				Appearance ap = mesh.getAppearance(ro.submeshIndex);

				if (indices != null && ap != null) {
					VertexBuffer vb = meshMorph.getMorphedVertexBuffer(mesh);
					renderVertex(vb, indices, ap, ro.trans, mesh.getScope(), ro.alphaFactor);
				}
			} else {
				renderSprite((Sprite3D) ro.node, ro.trans, ro.alphaFactor);
			}
		}

		renderPipe.clear();
		meshMorph.clearCache();
		if ((this instanceof Emulator3D) && AppSettings.m3gFlushImmediately)
			swapBuffers();
	}

	private void renderSprite(Sprite3D sprite, Transform transform, float alphaFactor) {
		if (this instanceof Emulator3D) Profiler3D.LWJGL_renderSpriteCount++;

		float[] origin = new float[]{0.0F, 0.0F, 0.0F, 1.0F};
		float[] unitX = new float[]{1.0F, 0.0F, 0.0F, 1.0F};
		float[] unitY = new float[]{0.0F, 1.0F, 0.0F, 1.0F};
		Transform modelView;
		(modelView = new Transform(getCameraTransform())).postMultiply(transform);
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
		getCamera().getProjection(projection);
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
					GL11.glViewport(extendedX, getTargetHeight() - extendedY - extendedHeight, extendedWidth, extendedHeight);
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

	private void releaseTexture(int id) {
		boolean view = this instanceof M3GView3D;
		GL11.glDeleteTextures(id);
		usedGLTextures.removeElement(id);
		unusedGLTextures.removeElement(id);
		if (texturesTable.containsKey(id)) {
			Image2D img = texturesTable.get(id);
			if (img != null)
				img._setId(view, 0);
		}
		texturesTable.remove(id);
	}

	public void finalizeTexture(Image2D image2D) {
		boolean view = this instanceof M3GView3D;
		int id = image2D._getId(view);
		if (id == 0) return;

		if (usedGLTextures.contains(id))
			usedGLTextures.removeElement(id);

		if (!unusedGLTextures.contains(id))
			unusedGLTextures.add(id);

		image2D._setId(view, 0);
	}

	public void releaseTextures(boolean unusedOnly) {
		if (!unusedOnly) while (!usedGLTextures.isEmpty()) releaseTexture(usedGLTextures.get(0));
		while (!unusedGLTextures.isEmpty()) releaseTexture(unusedGLTextures.get(0));
	}

	public void clearTexturesOnFail() {
		boolean view = this instanceof M3GView3D;
		unusedGLTextures.clear();
		usedGLTextures.clear();
		for (Image2D img : texturesTable.values()) {
			img._setId(view, 0);
		}
	}

	public boolean useGL11() {
		return !capabilities.OpenGL12;
	}

	public MeshMorph getMeshMorph() {
		return meshMorph;
	}

	public void clearBackgound(final Object p0) {
		clearBackground(p0);
	}

	public abstract Camera getCamera();
	public abstract Transform getCameraTransform();
	public abstract Vector getLights();
	public abstract Vector getLightsTransform();
	public abstract boolean isXrayEnabled();
	public abstract boolean isDepthBufferEnabled();
	public abstract int getTargetHeight();
	public abstract void sync(Runnable r);
	public abstract void async(Runnable r);
	public abstract void swapBuffers();

}

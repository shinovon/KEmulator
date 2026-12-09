package emulator.graphics3D.view;

import emulator.AppSettings;
import emulator.Emulator;
import emulator.graphics3D.G3DUtils;
import emulator.graphics3D.Transform3D;
import emulator.graphics3D.Vector4f;
import emulator.graphics3D.lwjgl.Common3D;
import emulator.graphics3D.lwjgl.Emulator3D;
import emulator.graphics3D.lwjgl.GLCanvasUtil;
import emulator.graphics3D.lwjgl.LWJGLUtil;
import emulator.graphics3D.m3g.LightsCache;
import emulator.graphics3D.m3g.MeshMorph;
import emulator.graphics3D.m3g.RenderObject;
import emulator.graphics3D.m3g.RenderPipe;
import emulator.ui.swt.SWTFrontend;
import org.eclipse.swt.events.PaintEvent;
import org.eclipse.swt.events.PaintListener;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.widgets.Canvas;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

import javax.microedition.m3g.*;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.Vector;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;

public final class M3GView3D extends Common3D implements PaintListener, Runnable {
	private static M3GView3D instance;
	private boolean xray;
	private static Camera camera;
	private static Transform cameraTransform = new Transform();
	private static Vector lights = new Vector();
	private static Vector lightsTransforms = new Vector();
	private static Canvas canvas;
	private static ByteBuffer buffer;
	private static ImageData bufferImage;
	private static long window;
	private boolean paintListenerSet;

	private M3GView3D() {
		instance = this;
		this.depthRangeNear = 0.0F;
		this.depthRangeFar = 1.0F;
	}

	public static M3GView3D getViewInstance() {
		if (instance == null) {
			instance = new M3GView3D();
		}

		return instance;
	}

	public boolean isRenderInvisibleNodes() {
		return renderPipe.isRenderInvisibleNodes();
	}

	public void setRenderInvisibleNodes(boolean render) {
		renderPipe.setRenderInvisibleNodes(render);
	}

	public final void setXray(boolean xray) {
		this.xray = xray;
	}

	protected void setupViewport() {
		GL11.glViewport(0, 0, this.viewportWidth, this.viewportHeight);
		GL11.glScissor(0, 0, this.viewportWidth, this.viewportHeight);
	}

	public final boolean init(Canvas canvas) {
		M3GView3D.canvas = canvas;

		try {
			GLCanvasUtil.makeCurrent(canvas);
			getCapabilities();
		} catch (Exception e) {
			e.printStackTrace();
			if (window == 0) {
				if (!glfwInit())
					return false;

				glfwDefaultWindowHints();
				glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
				glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);

				window = glfwCreateWindow(400, 300, "M3GView", 0, 0);
				if (window == 0)
					return false;
			}

			glfwMakeContextCurrent(window);
			getCapabilities();

			SWTFrontend.getDisplay().syncExec(this);
		}
		hints();

		return true;
	}

	private void getCapabilities() {
		if (capabilities == null) {
			capabilities = GL.createCapabilities();
			return;
		}
		try {
			capabilities = GL.getCapabilities();
		} catch (Exception e) {
			capabilities = GL.createCapabilities();
		}
	}

	private void hints() {
		GL11.glEnable(GL_SCISSOR_TEST);
		GL11.glEnable(GL_NORMALIZE);
		GL11.glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
		GL11.glDisable(GL_POINT_SMOOTH);
		GL11.glDisable(GL_LINE_SMOOTH);
		GL11.glDisable(GL_POLYGON_SMOOTH);
		GL11.glEnable(GL_DITHER);
	}

	public final void setCurrent(int w, int h) throws Exception {
		if (viewportHeight != w || viewportHeight != h) {
			viewportWidth = w;
			viewportHeight = h;
			if (window != 0) {
				bufferImage = new ImageData(w, h, 32, Emulator3D.swtPalleteData);
				buffer = BufferUtils.createByteBuffer(w * h * 4);
				glfwSetWindowSize(window, w, h);
			}
		}
	}


	public void paintControl(PaintEvent p) {
		GC gc = p.gc;
		if (bufferImage != null) {
			Image img = new Image(null, bufferImage);
			gc.drawImage(img, 0, 0);
			img.dispose();
		}
	}

	public void swapBuffers() {
		GL11.glFinish();
		if (window != 0) {
			buffer.rewind();
			GL11.glReadPixels(0, 0, viewportWidth, viewportHeight, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
			int rowBytes = bufferImage.width << 2;
			int offset = bufferImage.data.length - rowBytes;

			for (int i = bufferImage.height; i > 0; --i) {
				buffer.get(bufferImage.data, offset, rowBytes);
				offset -= rowBytes;
			}
		}
		SWTFrontend.getDisplay().syncExec(this);
	}

	public void run() {
		if (window != 0 && !paintListenerSet) {
			paintListenerSet = true;
			canvas.addPaintListener(this);
			return;
		}
		try {
			if (canvas.isDisposed()) return;
			if (window == 0) {
				GLCanvasUtil.swapBuffers(canvas);
			}
			canvas.redraw();
		} catch (Exception ignored) {}
	}

	public static void releaseContext() {
		if (window != 0) {
			glfwMakeContextCurrent(0);
			return;
		}
		try {
			GLCanvasUtil.releaseContext(canvas);
		} catch (Exception ignored) {}
	}

	public static void setCamera(Camera cam, Transform transform) {
		if (transform != null) {
			cameraTransform.set(transform);
			((Transform3D) cameraTransform.getImpl()).invert();
		} else {
			cameraTransform.setIdentity();
		}

		camera = cam;
	}

	public static int addLight(Light light, Transform transform) {
		if (light == null) {
			throw new NullPointerException();
		} else {
			lights.add(light);
			if (transform == null) {
				lightsTransforms.add(new Transform());
			} else {
				lightsTransforms.add(new Transform(transform));
			}

			return lights.size();
		}
	}

	public static void resetLights() {
		lights.clear();
		lightsTransforms.clear();
	}

	public final void collectWorldLights(World world) {
		resetLights();
		this.collectLights(world, world);
	}

	private void collectLights(World world, Group group) {
		Transform transform = new Transform();

		for (int i = 0; i < group.getChildCount(); ++i) {
			Node child;
			if ((child = group.getChild(i)) instanceof Light && child.getTransformTo(world, transform)) {
				lights.add(child);
				lightsTransforms.add(new Transform(transform));
			} else if (child instanceof Group) {
				this.collectLights(world, (Group) child);
			} else if (child instanceof SkinnedMesh) {
				this.collectLights(world, ((SkinnedMesh) child).getSkeleton());
			}
		}

	}

	public final void drawGrid(float cellSize) {
		this.setupViewport();
		this.setupDepth();
		setupCamera();
		GL11.glPolygonMode(GL_FRONT_AND_BACK, GL_FILL);
		GL11.glDisable(GL_CULL_FACE);
		GL11.glShadeModel(GL_SMOOTH);
		GL11.glFrontFace(GL_CCW);
		GL11.glEnable(GL_DEPTH_TEST);
		GL11.glDepthFunc(GL_ALWAYS);
		GL11.glDisable(GL_ALPHA_TEST);
		GL11.glDisable(GL_BLEND);
		GL11.glDisable(GL_POLYGON_OFFSET_FILL);
		GL11.glDisable(GL_LIGHTING);
		GL11.glDisable(GL_FOG);
		GL11.glColor4ub((byte) 70, (byte) 121, (byte) -80, (byte) -1);
		GL11.glDisableClientState(GL_COLOR_ARRAY);
		GL11.glDisableClientState(GL_NORMAL_ARRAY);
		float halfExtent = cellSize * 5.0F;
		boolean filled = true;
		GL11.glMatrixMode(GL_MODELVIEW);
		GL11.glBegin(GL_QUADS);
		float next = -halfExtent;

		while (true) {
			float x = next;
			if (next >= halfExtent) {
				GL11.glEnd();
				return;
			}

			next = -halfExtent;

			while (true) {
				float z = next;
				if (next >= halfExtent) {
					filled = !filled;
					next = x + cellSize;
					break;
				}

				if (filled) {
					GL11.glVertex3f(x, 0.0F, z);
					GL11.glVertex3f(x + cellSize, 0.0F, z);
					GL11.glVertex3f(x + cellSize, 0.0F, z + cellSize);
					GL11.glVertex3f(x, 0.0F, z + cellSize);
				}

				filled = !filled;
				next = z + cellSize;
			}
		}
	}

	public final void drawAxis() {
		this.setupViewport();
		this.setupDepth();
		setupCamera();
		GL11.glPolygonMode(GL_FRONT_AND_BACK, GL_FILL);
		GL11.glDisable(GL_CULL_FACE);
		GL11.glShadeModel(GL_SMOOTH);
		GL11.glFrontFace(GL_CCW);
		GL11.glEnable(GL_DEPTH_TEST);
		GL11.glDepthFunc(GL_ALWAYS);
		GL11.glDisable(GL_ALPHA_TEST);
		GL11.glDisable(GL_BLEND);
		GL11.glDisable(GL_POLYGON_OFFSET_FILL);
		GL11.glDisable(GL_LIGHTING);
		GL11.glDisable(GL_FOG);
		GL11.glDisableClientState(GL_COLOR_ARRAY);
		GL11.glDisableClientState(GL_NORMAL_ARRAY);
		GL11.glMatrixMode(GL_MODELVIEW);
		GL11.glColor4ub((byte) -1, (byte) 0, (byte) 0, (byte) -1);
		GL11.glBegin(GL_LINES);
		GL11.glVertex3f(0.0F, 0.0F, 0.0F);
		GL11.glVertex3f(1.0F, 0.0F, 0.0F);
		GL11.glEnd();
		GL11.glBegin(GL_TRIANGLE_FAN);
		GL11.glVertex3f(1.3F, 0.0F, 0.0F);
		GL11.glVertex3f(1.0F, 0.1F, 0.1F);
		GL11.glVertex3f(1.0F, -0.1F, 0.1F);
		GL11.glVertex3f(1.0F, -0.1F, -0.1F);
		GL11.glVertex3f(1.0F, 0.1F, -0.1F);
		GL11.glVertex3f(1.0F, 0.1F, 0.1F);
		GL11.glEnd();
		GL11.glColor4ub((byte) 0, (byte) -1, (byte) 0, (byte) -1);
		GL11.glBegin(GL_LINES);
		GL11.glVertex3f(0.0F, 0.0F, 0.0F);
		GL11.glVertex3f(0.0F, 1.0F, 0.0F);
		GL11.glEnd();
		GL11.glBegin(GL_TRIANGLE_FAN);
		GL11.glVertex3f(0.0F, 1.3F, 0.0F);
		GL11.glVertex3f(0.1F, 1.0F, 0.1F);
		GL11.glVertex3f(-0.1F, 1.0F, 0.1F);
		GL11.glVertex3f(-0.1F, 1.0F, -0.1F);
		GL11.glVertex3f(0.1F, 1.0F, -0.1F);
		GL11.glVertex3f(0.1F, 1.0F, 0.1F);
		GL11.glEnd();
		GL11.glColor4ub((byte) 0, (byte) 0, (byte) -1, (byte) -1);
		GL11.glBegin(GL_LINES);
		GL11.glVertex3f(0.0F, 0.0F, 0.0F);
		GL11.glVertex3f(0.0F, 0.0F, 1.0F);
		GL11.glEnd();
		GL11.glBegin(GL_TRIANGLE_FAN);
		GL11.glVertex3f(0.0F, 0.0F, 1.3F);
		GL11.glVertex3f(0.1F, 0.1F, 1.0F);
		GL11.glVertex3f(-0.1F, 0.1F, 1.0F);
		GL11.glVertex3f(-0.1F, -0.1F, 1.0F);
		GL11.glVertex3f(0.1F, -0.1F, 1.0F);
		GL11.glVertex3f(0.1F, 0.1F, 1.0F);
		GL11.glEnd();
	}

	public Camera getCamera() {
		return camera;
	}

	public Transform getCameraTransform() {
		return cameraTransform;
	}

	public Vector getLights() {
		return lights;
	}

	public Vector getLightsTransform() {
		return lightsTransforms;
	}

	public boolean isXrayEnabled() {
		return xray;
	}

	public boolean isDepthBufferEnabled() {
		return true;
	}

	public int getTargetHeight() {
		return viewportHeight;
	}

	public void sync(Runnable r) {
		r.run();
	}

	public void async(Runnable r) {
		r.run();
	}
}

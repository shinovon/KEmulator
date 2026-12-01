package emulator.graphics3D.egl;

import org.lwjgl.opengl.GL11;

import javax.microedition.khronos.egl.*;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.m3g.Background;
import javax.microedition.m3g.Image2D;

/**
 * EGL10
 */
public class EGL10Impl implements EGL10 {
	static EGL10Impl egl;
	public static emulator.graphics3D.lwjgl.Emulator3D g3d;

	public EGL10Impl() {
		super();
	}

	public static EGL10Impl getEgl() {
		if (EGL10Impl.egl == null) {
			EGL10Impl.egl = new EGL11Impl();
			EGL10Impl.g3d = emulator.graphics3D.lwjgl.Emulator3D.getInstance();
		}
		return EGL10Impl.egl;
	}

	public boolean eglChooseConfig(final EGLDisplay eglDisplay, final int[] attrib_list, final EGLConfig[] configs, final int config_size, final int[] num_config) {
		if (eglDisplay == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (configs != null && configs.length < config_size) {
			throw new IllegalArgumentException("configs != null && configs.length < config_size");
		}
		if (!isAttributeListTerminated(attrib_list)) {
			throw new IllegalArgumentException("attrib_list not terminated with EGL.EGL_NONE");
		}
		if (num_config != null && num_config.length < 1) {
			throw new IllegalArgumentException("num_config != null && num_config.length < 1");
		}
		if (configs != null) {
			configs[0] = EGLConfigImpl.getOrCreate(1);
		}
		if (num_config != null)
			num_config[0] = EGLConfigImpl.copyConfigsAndGetCount(configs);
		return true;
	}

	public boolean eglCopyBuffers(final EGLDisplay eglDisplay, final EGLSurface eglSurface, final Object o) {
		return false;
	}

	public EGLContext eglCreateContext(final EGLDisplay eglDisplay, final EGLConfig eglConfig, final EGLContext share_context, final int[] attrib_list) {
		if (eglDisplay == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (eglConfig == null) {
			throw new IllegalArgumentException("config == null");
		}
		if (share_context == null) {
			throw new IllegalArgumentException("share_context == null");
		}
		if (!isAttributeListTerminated(attrib_list)) {
			throw new IllegalArgumentException("attrib_list not terminated with EGL.EGL_NONE");
		}
		return EGLContextImpl.getOrCreate(1);
	}

	public EGLSurface eglCreatePbufferSurface(final EGLDisplay eglDisplay, final EGLConfig eglConfig, final int[] array) {
		if (eglDisplay == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (eglConfig == null) {
			throw new IllegalArgumentException("config == null");
		}
		if (!isAttributeListTerminated(array)) {
			throw new IllegalArgumentException("attrib_list not terminated with EGL.EGL_NONE");
		}
		int n = 0;
		int n2 = 0;
		if (array != null) {
			for (int i = 0; i < array.length; i += 2) {
				if (array[i] == EGL10.EGL_WIDTH) {
					n = array[i + 1];
				} else if (array[i] == EGL10.EGL_HEIGHT) {
					n2 = array[i + 1];
				}
			}
		}
		final EGLSurfaceImpl surface = EGLSurfaceImpl.getOrCreate(3, n, n2);
		surface.setGraphics(Image.createImage(n, n2).getGraphics());
		return surface;
	}

	public EGLSurface eglCreatePixmapSurface(final EGLDisplay eglDisplay, final EGLConfig eglConfig, final Object o, final int[] array) {
		if (eglDisplay == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (eglConfig == null) {
			throw new IllegalArgumentException("config == null");
		}
		if (!isAttributeListTerminated(array)) {
			throw new IllegalArgumentException("attrib_list not terminated with EGL.EGL_NONE");
		}
		if (o == null) {
			throw new IllegalArgumentException("pixmap == null");
		}
		if (!(o instanceof Graphics)) {
			throw new IllegalArgumentException("pixmap is not a Graphics instance");
		}
		final Graphics graphics;
		final EGLSurfaceImpl surface;
		(surface = EGLSurfaceImpl.getOrCreate(2, (graphics = (Graphics) o).getImage().getWidth(), graphics.getImage().getHeight())).setGraphics(graphics);
		return surface;
	}

	public EGLSurface eglCreateWindowSurface(final EGLDisplay eglDisplay, final EGLConfig eglConfig, final Object o, final int[] array) {
		if (eglDisplay == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (eglConfig == null) {
			throw new IllegalArgumentException("config == null");
		}
		if (!isAttributeListTerminated(array)) {
			throw new IllegalArgumentException("attrib_list not terminated with EGL.EGL_NONE");
		}
		if (!(o instanceof Graphics)) {
			throw new IllegalArgumentException("win is not a Canvas, GameCanvas, EGLCanvas, or Graphics");
		}
		final Graphics graphics;
		final EGLSurfaceImpl surface;
		(surface = EGLSurfaceImpl.getOrCreate(1, (graphics = (Graphics) o).getImage().getWidth(), graphics.getImage().getHeight())).setGraphics(graphics);
		return surface;
	}

	public boolean eglDestroyContext(final EGLDisplay eglDisplay, final EGLContext eglContext) {
		return false;
	}

	public boolean eglDestroySurface(final EGLDisplay eglDisplay, final EGLSurface eglSurface) {
		return false;
	}

	public boolean eglGetConfigAttrib(final EGLDisplay eglDisplay, final EGLConfig eglConfig, final int n, final int[] array) {
		return false;
	}

	public boolean eglGetConfigs(final EGLDisplay eglDisplay, final EGLConfig[] array, final int n, final int[] array2) {
		if (eglDisplay == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (array != null && array.length < n) {
			throw new IllegalArgumentException("configs != null && configs.length < config_size");
		}
		if (array2 != null && array2.length < 1) {
			throw new IllegalArgumentException("num_config != null && num_config.length < 1");
		}
		array2[0] = EGLConfigImpl.copyConfigsAndGetCount(array);
		return true;
	}

	public EGLContext eglGetCurrentContext() {
		final EGLContext value;
		if ((value = (EGLContext) GL10Impl.threadToContext.get(Thread.currentThread())) == null) {
			return EGL10.EGL_NO_CONTEXT;
		}
		return value;
	}

	public EGLDisplay eglGetCurrentDisplay() {
		final EGLContextImpl c;
		if ((c = (EGLContextImpl) this.eglGetCurrentContext()) != EGL10.EGL_NO_CONTEXT) {
			return c.getDisplay();
		}
		return EGL10.EGL_NO_DISPLAY;
	}

	public EGLSurface eglGetCurrentSurface(final int n) {
		if (n != EGL10.EGL_READ && n != EGL10.EGL_DRAW) {
			throw new IllegalArgumentException("readdraw not one of EGL.EGL_READ or EGL.EGL_DRAW");
		}
		final EGLContextImpl c;
		if ((c = (EGLContextImpl) this.eglGetCurrentContext()) == EGL10.EGL_NO_CONTEXT) {
			return EGL10.EGL_NO_SURFACE;
		}
		if (n == EGL10.EGL_READ) {
			return c.getReadSurface();
		}
		return c.getDrawSurface();
	}

	public EGLDisplay eglGetDisplay(final Object display) {
		if (display == EGL10.EGL_DEFAULT_DISPLAY) {
			return EGLDisplayImpl.getOrCreate(1);
		}
		throw new IllegalArgumentException("display != EGL.EGL_DEFAULT_DISPLAY");
	}

	public int eglGetError() {
		return 0;
	}

	public boolean eglInitialize(final EGLDisplay display, final int[] maj_min) {
		if (display == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (maj_min != null && maj_min.length < 2) {
			throw new IllegalArgumentException("major_minor != null && major_minor.length < 2");
		}
		EGLConfigImpl.getOrCreate(1);
		EGLConfigImpl.getOrCreate(2);
		EGLConfigImpl.getOrCreate(3);
		if (maj_min != null) {
			maj_min[maj_min[0] = 1] = 1;
		}
		return true;
	}

	public boolean eglMakeCurrent(final EGLDisplay display, final EGLSurface draw, final EGLSurface read, final EGLContext context) {
		if (display == null) {
			throw new IllegalArgumentException("display == null");
		}
		if (draw == null) {
			throw new IllegalArgumentException("draw == null (perhaps you meant EGL.EGL_NO_SURFACE)");
		}
		if (read == null) {
			throw new IllegalArgumentException("read == null (perhaps you meant EGL.EGL_NO_SURFACE)");
		}
		if (context == null) {
			throw new IllegalArgumentException("context == null (perhaps you meant EGL.EGL_NO_CONTEXT)");
		}
		final Thread currentThread = Thread.currentThread();
		if (context == EGL10.EGL_NO_CONTEXT) {
			final Object value;
			if ((value = GL10Impl.threadToContext.get(currentThread)) != null) {
				final EGLContextImpl c;
				if ((c = (EGLContextImpl) value).shouldDestroyOnUnbind()) {
					this.eglDestroyContext(c.getDisplay(), c);
				}
				c.setDisplay(null);
				c.setDrawSurface(null);
				c.setReadSurface(null);
				GL10Impl.contextToThread.remove(c);
				GL10Impl.displayThread.remove(c);
				GL10Impl.drawSurfaceThread.remove(c);
				GL10Impl.readSurfaceThread.remove(c);
				GL10Impl.threadToContext.remove(currentThread);
				EGL10Impl.g3d.releaseTarget();
			}
		} else {
			final EGLContextImpl c2;
			(c2 = (EGLContextImpl) context).setDisplay((EGLDisplayImpl) display);
			c2.setDrawSurface((EGLSurfaceImpl) draw);
			c2.setReadSurface((EGLSurfaceImpl) read);
			GL10Impl.contextToThread.put(c2, currentThread);
			GL10Impl.displayThread.put(c2, display);
			GL10Impl.drawSurfaceThread.put(c2, draw);
			GL10Impl.readSurfaceThread.put(c2, read);
			GL10Impl.threadToContext.put(currentThread, context);
			EGL10Impl.g3d.bindTarget(c2.getDrawSurface().getGraphics(), true);
//			EGL10Impl.g3d.async(() -> GL11.glEnable(GL11.GL_CULL_FACE));
		}
		return true;
	}

	public boolean eglQueryContext(final EGLDisplay eglDisplay, final EGLContext eglContext, final int n, final int[] array) {
		return true;
	}

	public String eglQueryString(final EGLDisplay eglDisplay, final int n) {
		return null;
	}

	public boolean eglQuerySurface(final EGLDisplay eglDisplay, final EGLSurface eglSurface, final int n, final int[] array) {
		return true;
	}

	public boolean eglSwapBuffers(final EGLDisplay eglDisplay, final EGLSurface eglSurface) {
		try {
			EGL10Impl.g3d.swapBuffers();
			return true;
		} catch (Exception ex) {
			ex.printStackTrace();
			return false;
		}
	}

	public boolean eglTerminate(final EGLDisplay eglDisplay) {
		return true;
	}

	public boolean eglWaitGL() {
		try {
			EGL10Impl.g3d.swapBuffers();
			return true;
		} catch (Exception ex) {
			ex.printStackTrace();
			return false;
		}
	}

	public boolean eglWaitNative(final int n, final Object o) {
		try {
			final Graphics graphics = (Graphics) o;
			EGL10Impl.g3d.setViewport(graphics.getClipX(), graphics.getClipY(), graphics.getClipWidth(), graphics.getClipHeight());
			final Background background;
			(background = new Background()).setColor(GL10Impl.clearColorArgb);
			background.setImage(new Image2D(99, new Image(graphics.getImage())));
			background.setCrop(graphics.getClipX(), graphics.getClipY(), graphics.getClipWidth(), graphics.getClipHeight());
			EGL10Impl.g3d.sync(() -> {
				EGL10Impl.g3d.clearBackgound(background);
				if (GL10Impl.lightingStateTouched) {
					GL11.glEnable(GL11.GL_LIGHTING);
				} else {
					GL11.glDisable(GL11.GL_LIGHTING);
				}
				if (GL10Impl.fogStateTouched) {
					GL11.glEnable(GL11.GL_FOG);
				} else {
					GL11.glDisable(GL11.GL_FOG);
				}
				GL11.glMatrixMode(GL10Impl.matrixMode);
			});
			return true;
		} catch (Exception ex) {
			ex.printStackTrace();
			return false;
		}
	}

	static boolean isAttributeListTerminated(final int[] array) {
		if (array == null) {
			return true;
		}
		for (int i = 0; i < array.length; i += 2) {
			if (array[i] == EGL10.EGL_NONE) {
				return true;
			}
		}
		return false;
	}
}

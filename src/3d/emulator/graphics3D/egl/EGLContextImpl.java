package emulator.graphics3D.egl;

import javax.microedition.khronos.egl.EGLContext;
import javax.microedition.khronos.opengles.GL;
import java.util.Hashtable;

/**
 * EGLContext
 */
public final class EGLContextImpl extends EGLContext {
	private static Hashtable contextsById;
	private GL gl;
	private EGLDisplayImpl display;
	private EGLSurfaceImpl drawSurface;
	private EGLSurfaceImpl readSurface;
	private boolean destroyOnUnbind;

	private EGLContextImpl(final int n) {
		super();
		this.gl = null;
		this.display = null;
		this.drawSurface = null;
		this.readSurface = null;
		this.destroyOnUnbind = false;
		synchronized (EGLContextImpl.contextsById) {
			EGLContextImpl.contextsById.put(new Integer(n), this);
		}
	}

	public final EGLDisplayImpl getDisplay() {
		return this.display;
	}

	public final void setDisplay(final EGLDisplayImpl display) {
		this.display = display;
	}

	public final EGLSurfaceImpl getDrawSurface() {
		return this.drawSurface;
	}

	public final void setDrawSurface(final EGLSurfaceImpl drawSurface) {
		this.drawSurface = drawSurface;
	}

	public final EGLSurfaceImpl getReadSurface() {
		return this.readSurface;
	}

	public final void setReadSurface(final EGLSurfaceImpl readSurface) {
		this.readSurface = readSurface;
	}

	public final boolean shouldDestroyOnUnbind() {
		return this.destroyOnUnbind;
	}

	public static EGLContextImpl getOrCreate(final int n) {
		synchronized (EGLContextImpl.contextsById) {
			final EGLContextImpl value;
			if ((value = (EGLContextImpl) EGLContextImpl.contextsById.get(new Integer(n))) == null) {
				return new EGLContextImpl(n);
			}
			return value;
		}
	}

	public final GL getGL() {
		synchronized (this) {
			if (this.gl == null) {
				this.gl = new GL11Impl(this);
			}
			return this.gl;
		}
	}

	static {
		EGLContextImpl.contextsById = new Hashtable();
	}
}

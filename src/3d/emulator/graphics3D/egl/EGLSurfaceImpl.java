package emulator.graphics3D.egl;

import javax.microedition.khronos.egl.EGLSurface;
import javax.microedition.lcdui.Graphics;
import java.util.Hashtable;

/**
 * EGLSurfaceImpl
 */
public final class EGLSurfaceImpl extends EGLSurface {
	static final Hashtable surfacesById;
	private int id;
	private Graphics graphics;

	private EGLSurfaceImpl(final int id, final int n, final int n2) {
		super();
		synchronized (EGLSurfaceImpl.surfacesById) {
			this.id = id;
			EGLSurfaceImpl.surfacesById.put(new Integer(id), this);
		}
	}

	public static EGLSurfaceImpl getOrCreate(final int n, final int n2, final int n3) {
		synchronized (EGLSurfaceImpl.surfacesById) {
			final EGLSurfaceImpl value;
			if ((value = (EGLSurfaceImpl) EGLSurfaceImpl.surfacesById.get(new Integer(n))) == null) {
				return new EGLSurfaceImpl(n, n2, n3);
			}
			return value;
		}
	}

	public static EGLSurfaceImpl getOrCreate(final int n) {
		return getOrCreate(n, -1, -1);
	}

	public final String toString() {
		return "EGLSurfaceImpl[" + this.id + "]";
	}

	public final void setGraphics(final Graphics graphics) {
		this.graphics = graphics;
	}

	public final Graphics getGraphics() {
		return this.graphics;
	}

	static {
		surfacesById = new Hashtable();
	}
}

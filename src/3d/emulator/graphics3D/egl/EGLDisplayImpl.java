package emulator.graphics3D.egl;

import javax.microedition.khronos.egl.EGLDisplay;
import java.util.Hashtable;

/**
 * EGLDisplayImpl
 */
public final class EGLDisplayImpl extends EGLDisplay {
	private static Hashtable displaysById;
	int id;

	private EGLDisplayImpl(final int id) {
		super();
		synchronized (EGLDisplayImpl.displaysById) {
			this.id = id;
			EGLDisplayImpl.displaysById.put(new Integer(id), this);
		}
	}

	public static EGLDisplayImpl getOrCreate(final int n) {
		synchronized (EGLDisplayImpl.displaysById) {
			final EGLDisplayImpl value;
			if ((value = (EGLDisplayImpl) EGLDisplayImpl.displaysById.get(new Integer(n))) == null) {
				return new EGLDisplayImpl(n);
			}
			return value;
		}
	}

	public final String toString() {
		return "EGLDisplayImpl[" + this.id + "]";
	}

	static {
		EGLDisplayImpl.displaysById = new Hashtable();
	}
}

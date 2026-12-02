package emulator.graphics3D.egl;

import javax.microedition.khronos.egl.EGLConfig;
import java.util.Hashtable;

/**
 * EGLConfigImpl
 */
public final class EGLConfigImpl extends EGLConfig {
	private static Hashtable configsById;
	int id;

	private EGLConfigImpl(final int id) {
		super();
		synchronized (EGLConfigImpl.configsById) {
			this.id = id;
			EGLConfigImpl.configsById.put(new Integer(id), this);
		}
	}

	public static EGLConfigImpl getOrCreate(final int n) {
		synchronized (EGLConfigImpl.configsById) {
			final EGLConfigImpl value;
			if ((value = (EGLConfigImpl) EGLConfigImpl.configsById.get(new Integer(n))) == null) {
				return new EGLConfigImpl(n);
			}
			return value;
		}
	}

	public static int copyConfigsAndGetCount(final EGLConfig[] array) {
		if (array != null) {
			EGLConfigImpl.configsById.values().toArray(array);
		}
		return EGLConfigImpl.configsById.values().size();
	}

	public final String toString() {
		return "EGLConfigImpl[" + this.id + "]";
	}

	static {
		EGLConfigImpl.configsById = new Hashtable();
	}
}

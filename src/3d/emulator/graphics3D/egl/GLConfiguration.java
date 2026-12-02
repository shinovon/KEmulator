package emulator.graphics3D.egl;

import javax.microedition.khronos.opengles.GL10;
import javax.microedition.khronos.opengles.GL11;
import javax.microedition.khronos.opengles.GL11Ext;
import javax.microedition.khronos.opengles.GL11ExtensionPack;

public final class GLConfiguration {
	public static boolean OES_draw_texture;
	public static boolean OES_matrix_pallete;
	public static boolean OES_texture_cube_map;
	public static boolean OES_blend_subtract;
	public static boolean OES_blend_func_separate;
	public static boolean OES_blend_equations_separate;
	public static boolean OES_framebuffer_object;

	public GLConfiguration() {
		super();
	}

	public static int getStateParameterCount(final int n) {
		switch (n) {
			case GL11.GL_POINT_SIZE:
			case GL11.GL_LINE_WIDTH:
			case GL10.GL_CULL_FACE:
			case GL11.GL_FRONT_FACE:
			case GL10.GL_LIGHT_MODEL_TWO_SIDE:
			case GL11.GL_SHADE_MODEL:
			case GL10.GL_FOG_DENSITY:
			case GL10.GL_FOG_START:
			case GL10.GL_FOG_END:
			case GL10.GL_FOG_MODE:
			case GL11.GL_DEPTH_WRITEMASK:
			case GL11.GL_DEPTH_CLEAR_VALUE:
			case GL11.GL_DEPTH_FUNC:
			case GL11.GL_STENCIL_CLEAR_VALUE:
			case GL11.GL_STENCIL_FUNC:
			case GL11.GL_STENCIL_VALUE_MASK:
			case GL11.GL_STENCIL_FAIL:
			case GL11.GL_STENCIL_PASS_DEPTH_FAIL:
			case GL11.GL_STENCIL_PASS_DEPTH_PASS:
			case GL11.GL_STENCIL_REF:
			case GL11.GL_STENCIL_WRITEMASK:
			case GL11.GL_MATRIX_MODE:
			case GL11.GL_MODELVIEW_STACK_DEPTH:
			case GL11.GL_PROJECTION_STACK_DEPTH:
			case GL11.GL_TEXTURE_STACK_DEPTH:
			case GL11.GL_ALPHA_TEST_FUNC:
			case GL11.GL_ALPHA_TEST_REF:
			case GL11.GL_BLEND_DST:
			case GL11.GL_BLEND_SRC:
			case GL11.GL_LOGIC_OP_MODE:
			case GL10.GL_PERSPECTIVE_CORRECTION_HINT:
			case GL10.GL_POINT_SMOOTH_HINT:
			case GL10.GL_LINE_SMOOTH_HINT:
			case GL10.GL_FOG_HINT:
			case GL10.GL_UNPACK_ALIGNMENT:
			case GL10.GL_PACK_ALIGNMENT:
			case GL10.GL_MAX_LIGHTS:
			case GL11.GL_MAX_CLIP_PLANES:
			case GL10.GL_MAX_TEXTURE_SIZE:
			case GL10.GL_MAX_MODELVIEW_STACK_DEPTH:
			case GL10.GL_MAX_PROJECTION_STACK_DEPTH:
			case GL10.GL_MAX_TEXTURE_STACK_DEPTH:
			case GL10.GL_SUBPIXEL_BITS:
			case GL10.GL_RED_BITS:
			case GL10.GL_GREEN_BITS:
			case GL10.GL_BLUE_BITS:
			case GL10.GL_ALPHA_BITS:
			case GL10.GL_DEPTH_BITS:
			case GL10.GL_STENCIL_BITS:
			case GL11.GL_POLYGON_OFFSET_UNITS:
			case GL11ExtensionPack.GL_BLEND_EQUATION:
			case GL11.GL_POLYGON_OFFSET_FACTOR:
			case GL11.GL_TEXTURE_BINDING_2D:
			case GL11.GL_VERTEX_ARRAY_SIZE:
			case GL11.GL_VERTEX_ARRAY_TYPE:
			case GL11.GL_VERTEX_ARRAY_STRIDE:
			case GL11.GL_NORMAL_ARRAY_TYPE:
			case GL11.GL_NORMAL_ARRAY_STRIDE:
			case GL11.GL_COLOR_ARRAY_SIZE:
			case GL11.GL_COLOR_ARRAY_TYPE:
			case GL11.GL_COLOR_ARRAY_STRIDE:
			case GL11.GL_TEXTURE_COORD_ARRAY_SIZE:
			case GL11.GL_TEXTURE_COORD_ARRAY_TYPE:
			case GL11.GL_TEXTURE_COORD_ARRAY_STRIDE:
			case GL11ExtensionPack.GL_BLEND_DST_RGB:
			case GL11ExtensionPack.GL_BLEND_SRC_RGB:
			case GL11ExtensionPack.GL_BLEND_DST_ALPHA:
			case GL11ExtensionPack.GL_BLEND_SRC_ALPHA:
			case GL10.GL_MAX_ELEMENTS_VERTICES:
			case GL10.GL_MAX_ELEMENTS_INDICES:
			case GL10.GL_MAX_TEXTURE_UNITS:
			case GL11ExtensionPack.GL_MAX_CUBE_MAP_TEXTURE_SIZE:
			case GL10.GL_NUM_COMPRESSED_TEXTURE_FORMATS:
			case GL11Ext.GL_MAX_VERTEX_UNITS_OES:
			case GL11Ext.GL_WEIGHT_ARRAY_TYPE_OES:
			case GL11Ext.GL_WEIGHT_ARRAY_STRIDE_OES:
			case GL11Ext.GL_WEIGHT_ARRAY_SIZE_OES:
			case GL11ExtensionPack.GL_BLEND_EQUATION_ALPHA:
			case GL11Ext.GL_MAX_PALETTE_MATRICES_OES:
			case GL11Ext.GL_MATRIX_INDEX_ARRAY_SIZE_OES:
			case GL11Ext.GL_MATRIX_INDEX_ARRAY_STRIDE_OES:
			case GL11.GL_VERTEX_ARRAY_BUFFER_BINDING:
			case GL11.GL_NORMAL_ARRAY_BUFFER_BINDING:
			case GL11.GL_COLOR_ARRAY_BUFFER_BINDING:
			case GL11.GL_TEXTURE_COORD_ARRAY_BUFFER_BINDING:
			case GL11Ext.GL_WEIGHT_ARRAY_BUFFER_BINDING_OES:
			case GL11.GL_POINT_SIZE_ARRAY_TYPE_OES:
			case GL11.GL_POINT_SIZE_ARRAY_STRIDE_OES:
			case GL10.GL_IMPLEMENTATION_COLOR_READ_TYPE_OES:
			case GL10.GL_IMPLEMENTATION_COLOR_READ_FORMAT_OES:
			case GL11Ext.GL_MATRIX_INDEX_ARRAY_BUFFER_BINDING_OES:
			case GL11.GL_POINT_SIZE_ARRAY_BUFFER_BINDING_OES: {
				return 1;
			}
			case GL10.GL_SMOOTH_POINT_SIZE_RANGE:
			case GL10.GL_SMOOTH_LINE_WIDTH_RANGE:
			case GL11.GL_DEPTH_RANGE:
			case GL10.GL_MAX_VIEWPORT_DIMS:
			case GL10.GL_ALIASED_POINT_SIZE_RANGE:
			case GL10.GL_ALIASED_LINE_WIDTH_RANGE: {
				return 2;
			}
			case GL10.GL_LIGHT_MODEL_AMBIENT:
			case GL10.GL_FOG_COLOR:
			case GL11.GL_VIEWPORT:
			case GL11.GL_SCISSOR_BOX:
			case GL11.GL_COLOR_CLEAR_VALUE:
			case GL11.GL_COLOR_WRITEMASK: {
				return 4;
			}
			case GL10.GL_COMPRESSED_TEXTURE_FORMATS: {
				return 10;
			}
			case GL11.GL_MODELVIEW_MATRIX:
			case GL11.GL_PROJECTION_MATRIX:
			case GL11.GL_TEXTURE_MATRIX:
			case GL11.GL_MODELVIEW_MATRIX_FLOAT_AS_INT_BITS_OES:
			case GL11.GL_PROJECTION_MATRIX_FLOAT_AS_INT_BITS_OES:
			case GL11.GL_TEXTURE_MATRIX_FLOAT_AS_INT_BITS_OES: {
				return 16;
			}
			default: {
				System.out.println("GLConfiguration: glGetNumParams called with pname=" + n);
				return 0;
			}
		}
	}

	public static int getBufferParameterCount() {
		return 1;
	}

	public static int getLightParameterCount(final int n) {
		switch (n) {
			case GL10.GL_SPOT_EXPONENT:
			case GL10.GL_SPOT_CUTOFF:
			case GL10.GL_CONSTANT_ATTENUATION:
			case GL10.GL_LINEAR_ATTENUATION:
			case GL10.GL_QUADRATIC_ATTENUATION: {
				return 1;
			}
			case GL10.GL_SPOT_DIRECTION: {
				return 3;
			}
			case GL10.GL_AMBIENT:
			case GL10.GL_DIFFUSE:
			case GL10.GL_SPECULAR:
			case GL10.GL_POSITION:
			case GL10.GL_EMISSION: {
				return 4;
			}
			default: {
				System.out.println("GLConfiguration: glLightNumParams called with pname=" + n);
				return 0;
			}
		}
	}

	public static int getLightModelParameterCount(final int n) {
		switch (n) {
			case GL10.GL_LIGHT_MODEL_AMBIENT: {
				return 4;
			}
			case GL10.GL_LIGHT_MODEL_TWO_SIDE: {
				return 1;
			}
			default: {
				System.out.println("GLConfiguration: glLightModelNumParams called with pname=" + n);
				return 0;
			}
		}
	}

	public static int getMaterialParameterCount(final int n) {
		switch (n) {
			case GL10.GL_AMBIENT:
			case GL10.GL_DIFFUSE:
			case GL10.GL_SPECULAR:
			case GL10.GL_EMISSION: {
				return 4;
			}
			case GL10.GL_SHININESS: {
				return 1;
			}
			default: {
				System.out.println("GLConfiguration: glMaterialNumParams called with pname=" + n);
				return 0;
			}
		}
	}

	public static int getPointParameterCount(final int n) {
		if (n == GL11.GL_POINT_DISTANCE_ATTENUATION) {
			return 3;
		}
		return 1;
	}

	public static int getTexEnvParameterCount(final int n) {
		switch (n) {
			case GL10.GL_TEXTURE_ENV_MODE:
			case GL11.GL_COMBINE_RGB:
			case GL11.GL_COMBINE_ALPHA:
			case GL11.GL_COORD_REPLACE_OES: {
				return 1;
			}
			case GL10.GL_TEXTURE_ENV_COLOR: {
				return 4;
			}
			default: {
				System.out.println("GLConfiguration: glTexEnvNumParams called with pname=" + n);
				return 0;
			}
		}
	}

	public static int getTexGenParameterCount() {
		return 1;
	}

	public static int getTexParameterCount(final int n) {
		switch (n) {
			case GL10.GL_TEXTURE_MAG_FILTER:
			case GL10.GL_TEXTURE_MIN_FILTER:
			case GL10.GL_TEXTURE_WRAP_S:
			case GL10.GL_TEXTURE_WRAP_T:
			case GL11.GL_GENERATE_MIPMAP: {
				return 1;
			}
			case GL11Ext.GL_TEXTURE_CROP_RECT_OES: {
				return 4;
			}
			default: {
				return 0;
			}
		}
	}

	static {
		GLConfiguration.OES_draw_texture = false;
		GLConfiguration.OES_matrix_pallete = true;
		GLConfiguration.OES_texture_cube_map = true;
		GLConfiguration.OES_blend_subtract = true;
		GLConfiguration.OES_blend_func_separate = true;
		GLConfiguration.OES_blend_equations_separate = true;
	}
}

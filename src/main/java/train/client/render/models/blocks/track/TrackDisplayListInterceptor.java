package train.client.render.models.blocks.track;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;

/**
 * Lets a renderer run another track renderer unchanged while observing or replacing the model display list it draws.
 * Curved slopes use it to learn where a flat turn puts its model and then to draw a bent copy in exactly that place,
 * so no turn renderer's transforms have to be duplicated.
 */
@SideOnly(Side.CLIENT)
public final class TrackDisplayListInterceptor
{
	private enum Mode { NONE, CAPTURE, SUBSTITUTE }

	private static Mode mode = Mode.NONE;
	private static int capturedList = -1;
	private static final float[] capturedMatrix = new float[16];
	private static final FloatBuffer MATRIX_BUFFER = BufferUtils.createFloatBuffer(16);
	private static int substitutedList = -1;
	private static int substituteList = -1;

	private TrackDisplayListInterceptor()
	{
	}

	/**
	 * Draws a display list, or records or replaces it while an interception is active.
	 *
	 * @param displayList display list requested by a track renderer
	 */
	static void callList(int displayList)
	{
		switch (mode)
		{
			case CAPTURE:
				if (capturedList == -1)
				{
					capturedList = displayList;
					MATRIX_BUFFER.clear();
					GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX_BUFFER);
					MATRIX_BUFFER.get(capturedMatrix);
				}
				return;
			case SUBSTITUTE:
				GL11.glCallList(displayList == substitutedList ? substituteList : displayList);
				return;
			default:
				GL11.glCallList(displayList);
		}
	}

	/**
	 * Runs a render without drawing anything and returns the first model display list it requested, together with the
	 * model-view matrix in effect at that moment.
	 *
	 * @param render render to observe
	 * @param matrix receives the column-major model-view matrix
	 * @return requested display list, or -1 when the render drew no cached model
	 */
	public static int capture(Runnable render, float[] matrix)
	{
		mode = Mode.CAPTURE;
		capturedList = -1;
		try
		{
			render.run();
		}
		finally
		{
			mode = Mode.NONE;
		}
		System.arraycopy(capturedMatrix, 0, matrix, 0, 16);
		return capturedList;
	}

	/**
	 * Runs a render with one display list replaced by another.
	 *
	 * @param render render to run
	 * @param original display list to replace
	 * @param replacement display list drawn instead
	 */
	public static void substitute(Runnable render, int original, int replacement)
	{
		mode = Mode.SUBSTITUTE;
		substitutedList = original;
		substituteList = replacement;
		try
		{
			render.run();
		}
		finally
		{
			mode = Mode.NONE;
		}
	}
}

package train.client.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.AdvancedModelLoader;
import net.minecraftforge.client.model.IModelCustom;
import net.minecraftforge.client.model.obj.Face;
import net.minecraftforge.client.model.obj.GroupObject;
import net.minecraftforge.client.model.obj.Vertex;
import net.minecraftforge.client.model.obj.WavefrontObject;
import org.lwjgl.opengl.GL11;
import train.client.render.models.blocks.track.TrackDisplayListCache;
import train.client.render.models.blocks.track.TrackDisplayListInterceptor;
import train.common.library.track.CurvedSlopeGeometry;
import train.common.library.track.EnumCoreTrack;
import train.common.tile.TileTCRail;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Renders a curved slope by drawing the flat turn it is derived from with its model bent upwards along the arc.
 *
 * <p>The flat turn renderer runs unchanged, so every turn size, hand, facing and rail variant keeps its own model,
 * texture and placement transform. The renderer is run once without drawing to learn which model it draws and where;
 * every vertex of that model is then lifted by the slope height at its position on the arc and the bent copy is drawn
 * in place of the original. The ballast or supports below are drawn by {@link CurvedSlopeBallastRenderer}.</p>
 */
@SideOnly(Side.CLIENT)
public final class CurvedSlopeRenderRoute implements TrackRenderRoute
{
	/** Face texture offset Forge applies when it draws an OBJ model. */
	private static final float OBJ_TEXTURE_OFFSET = 0.0005F;

	private static final Map<String, Placement> PLACEMENTS = new HashMap<String, Placement>();
	private static final Map<String, BentModel> BENT_MODELS = new HashMap<String, BentModel>();
	private static final Map<String, WavefrontObject> MODELS = new HashMap<String, WavefrontObject>();

	private final EnumCoreTrack curvedCore;
	private final EnumCoreTrack modelCore;

	/**
	 * @param curvedCore curved slope core rendered by this route
	 */
	public CurvedSlopeRenderRoute(EnumCoreTrack curvedCore)
	{
		this.curvedCore = curvedCore;
		this.modelCore = CurvedSlopeGeometry.getModelCore(curvedCore);
	}

	@Override
	public void render(final TrackRenderContext context)
	{
		final TrackRenderRoute flatRoute = TrackRenderRouteCache.getPreview(context.track, modelCore);
		final TrackRenderContext flatContext = new TrackRenderContext(context.railTile, context.track, modelCore,
				context.facing, context.x, context.y, context.z, context.r, context.g, context.b, context.a);
		int facing = context.facing & 3;

		Placement placement = getPlacement(flatRoute, context, facing);
		BentModel bent = placement != null ? getBentModel(placement, facing, getCenter(context.railTile, facing)) : null;
		if (bent == null)
		{
			flatRoute.render(flatContext);
			return;
		}

		TrackDisplayListInterceptor.substitute(new Runnable()
		{
			@Override
			public void run()
			{
				flatRoute.render(flatContext);
			}
		}, placement.displayList, bent.displayList);

		double[] center = getCenter(context.railTile, facing);
		double radius = context.railTile != null && context.railTile.r > 0.0D
				? context.railTile.r : CurvedSlopeGeometry.getRadius(curvedCore);
		CurvedSlopeBallastRenderer.render(context, curvedCore, facing, center, radius,
				bent.minProgress, bent.maxProgress, bent.endProgress);
	}

	/** Returns the turn centre relative to the parent cell, from the placed rail or else from the placement rules. */
	private double[] getCenter(TileTCRail rail, int facing)
	{
		if (rail != null && rail.r > 0.0D)
		{
			return new double[]{rail.cx - rail.xCoord, rail.cz - rail.zCoord};
		}
		return CurvedSlopeGeometry.getRelativeCenter(curvedCore, facing);
	}

	/** Learns which model the flat turn draws for a facing and the transform from model space to cell space. */
	private Placement getPlacement(final TrackRenderRoute flatRoute, final TrackRenderContext context, final int facing)
	{
		String key = modelCore.name() + ":" + facing;
		if (PLACEMENTS.containsKey(key))
		{
			return PLACEMENTS.get(key);
		}

		float[] matrix = new float[16];
		GL11.glPushMatrix();
		GL11.glLoadIdentity();
		int displayList;
		try
		{
			displayList = TrackDisplayListInterceptor.capture(new Runnable()
			{
				@Override
				public void run()
				{
					flatRoute.render(new TrackRenderContext(null, context.track, modelCore, facing, 0, 0, 0, 1, 1, 1, 1));
				}
			}, matrix);
		}
		finally
		{
			GL11.glPopMatrix();
		}

		String modelPath = displayList != -1 ? TrackDisplayListCache.getModelPath(displayList) : null;
		Placement placement = modelPath != null ? new Placement(displayList, modelPath, matrix) : null;
		PLACEMENTS.put(key, placement);
		return placement;
	}

	/** Returns the bent copy of a placed model, compiling it the first time it is needed. */
	private BentModel getBentModel(Placement placement, int facing, double[] center)
	{
		String key = String.format(Locale.ROOT, "%s:%d:%s:%.3f:%.3f", placement.modelPath, facing, curvedCore.name(),
				center[0], center[1]);
		if (BENT_MODELS.containsKey(key))
		{
			return BENT_MODELS.get(key);
		}

		WavefrontObject model = getModel(placement.modelPath);
		BentModel bent = model != null ? bend(model, placement, facing, center) : null;
		BENT_MODELS.put(key, bent);
		return bent;
	}

	private static WavefrontObject getModel(String modelPath)
	{
		if (MODELS.containsKey(modelPath))
		{
			return MODELS.get(modelPath);
		}
		IModelCustom model = AdvancedModelLoader.loadModel(new ResourceLocation(modelPath));
		WavefrontObject wavefront = model instanceof WavefrontObject ? (WavefrontObject) model : null;
		MODELS.put(modelPath, wavefront);
		return wavefront;
	}

	/**
	 * Compiles a copy of the model with every vertex raised by the slope height at its position on the arc. The
	 * legacy 9x9 slope additionally pulls the 10x10 model one block towards its centre, which keeps the gauge.
	 */
	private BentModel bend(WavefrontObject model, Placement placement, int facing, double[] center)
	{
		boolean right = CurvedSlopeGeometry.isRightHanded(curvedCore);
		double sweep = CurvedSlopeGeometry.getSweep(curvedCore);
		double rise = CurvedSlopeGeometry.getRise(curvedCore);
		boolean legacy = CurvedSlopeGeometry.isLegacy9x(curvedCore);
		double[] side = CurvedSlopeGeometry.getSide(facing, right);
		// The 10x10 model is placed around a centre one block further out than the 9x9 slope's centre.
		double modelCenterX = legacy ? center[0] + side[0] : center[0];
		double modelCenterZ = legacy ? center[1] + side[1] : center[1];
		float[] m = placement.matrix;
		double[] inverse = invertLinear(m);
		if (inverse == null)
		{
			return null;
		}

		// Where the flat model ends on the arc. FoxTC's 45 degree turns end on the block corner where the next
		// diagonal track starts, which can lie a little short of or past the arc's end. A model ending short of it
		// reaches the full rise where it ends, so the rails meet the next track without a step.
		double modelEnd = -Double.MAX_VALUE;
		for (GroupObject group : model.groupObjects)
		{
			for (Face face : group.faces)
			{
				for (Vertex v : face.vertices)
				{
					double[] p = place(v, m, legacy, center, modelCenterX, modelCenterZ);
					double progress = CurvedSlopeGeometry.getUnclampedProgress(p[0], p[1], center[0], center[1], facing, right, sweep);
					modelEnd = Math.max(modelEnd, progress);
				}
			}
		}

		BentModel bent = new BentModel();
		bent.minProgress = Double.MAX_VALUE;
		bent.maxProgress = -Double.MAX_VALUE;
		bent.endProgress = modelEnd > 0.9D && modelEnd < 1.0D ? modelEnd : 1.0D;

		bent.displayList = GL11.glGenLists(1);
		GL11.glNewList(bent.displayList, GL11.GL_COMPILE);
		// Fetched after glNewList: Angelica swaps Tessellator.instance there.
		Tessellator tessellator = Tessellator.instance;
		for (GroupObject group : model.groupObjects)
		{
			if (group.faces.isEmpty())
			{
				continue;
			}
			tessellator.startDrawing(group.glDrawingMode);
			for (Face face : group.faces)
			{
				Vertex[] vertices = new Vertex[face.vertices.length];
				for (int i = 0; i < vertices.length; i++)
				{
					Vertex v = face.vertices[i];
					double px = m[0] * v.x + m[4] * v.y + m[8] * v.z + m[12];
					double pz = m[2] * v.x + m[6] * v.y + m[10] * v.z + m[14];
					double[] placed = place(v, m, legacy, center, modelCenterX, modelCenterZ);
					double bentX = placed[0];
					double bentZ = placed[1];
					double progress = CurvedSlopeGeometry.getUnclampedProgress(bentX, bentZ, center[0], center[1], facing, right, sweep);
					double dx = bentX - px;
					double dz = bentZ - pz;
					double dy = rise * CurvedSlopeGeometry.getRiseFraction(curvedCore, progress, bent.endProgress);
					bent.minProgress = Math.min(bent.minProgress, progress);
					bent.maxProgress = Math.max(bent.maxProgress, progress);


					vertices[i] = new Vertex(
							(float) (v.x + inverse[0] * dx + inverse[1] * dy + inverse[2] * dz),
							(float) (v.y + inverse[3] * dx + inverse[4] * dy + inverse[5] * dz),
							(float) (v.z + inverse[6] * dx + inverse[7] * dy + inverse[8] * dz));
				}
				addFace(tessellator, face, vertices);
			}
			tessellator.draw();
		}
		GL11.glEndList();
		return bent;
	}

	/**
	 * Returns where a model vertex lies, relative to the parent cell, before it is raised. The legacy 9x9 slope pulls
	 * the 10x10 model one block towards its centre, which keeps the gauge.
	 */
	private static double[] place(Vertex v, float[] m, boolean legacy, double[] center, double modelCenterX, double modelCenterZ)
	{
		double px = m[0] * v.x + m[4] * v.y + m[8] * v.z + m[12];
		double pz = m[2] * v.x + m[6] * v.y + m[10] * v.z + m[14];
		if (legacy)
		{
			double ox = px - modelCenterX;
			double oz = pz - modelCenterZ;
			double distance = Math.sqrt(ox * ox + oz * oz);
			if (distance > 1.0E-6D)
			{
				return new double[]{center[0] + ox / distance * (distance - 1.0D), center[1] + oz / distance * (distance - 1.0D)};
			}
		}
		return new double[]{px, pz};
	}

	/** Adds one face with bent vertices, mirroring Forge's {@code Face.addFaceForRender}. */
	private static void addFace(Tessellator tessellator, Face face, Vertex[] vertices)
	{
		if (vertices.length >= 3)
		{
			double ax = vertices[1].x - vertices[0].x;
			double ay = vertices[1].y - vertices[0].y;
			double az = vertices[1].z - vertices[0].z;
			double bx = vertices[2].x - vertices[0].x;
			double by = vertices[2].y - vertices[0].y;
			double bz = vertices[2].z - vertices[0].z;
			double nx = ay * bz - az * by;
			double ny = az * bx - ax * bz;
			double nz = ax * by - ay * bx;
			double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (length > 1.0E-9D)
			{
				tessellator.setNormal((float) (nx / length), (float) (ny / length), (float) (nz / length));
			}
		}

		boolean textured = face.textureCoordinates != null && face.textureCoordinates.length > 0;
		float averageU = 0.0F;
		float averageV = 0.0F;
		if (textured)
		{
			for (int i = 0; i < face.textureCoordinates.length; i++)
			{
				averageU += face.textureCoordinates[i].u;
				averageV += face.textureCoordinates[i].v;
			}
			averageU /= face.textureCoordinates.length;
			averageV /= face.textureCoordinates.length;
		}

		for (int i = 0; i < vertices.length; i++)
		{
			if (textured)
			{
				float u = face.textureCoordinates[i].u;
				float v = face.textureCoordinates[i].v;
				float offsetU = u > averageU ? -OBJ_TEXTURE_OFFSET : OBJ_TEXTURE_OFFSET;
				float offsetV = v > averageV ? -OBJ_TEXTURE_OFFSET : OBJ_TEXTURE_OFFSET;
				tessellator.addVertexWithUV(vertices[i].x, vertices[i].y, vertices[i].z, u + offsetU, v + offsetV);
			}
			else
			{
				tessellator.addVertex(vertices[i].x, vertices[i].y, vertices[i].z);
			}
		}
	}

	/** Inverts the 3x3 linear part of a column-major matrix into a row-major array. */
	private static double[] invertLinear(float[] m)
	{
		double a = m[0], b = m[4], c = m[8];
		double d = m[1], e = m[5], f = m[9];
		double g = m[2], h = m[6], i = m[10];
		double determinant = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
		if (Math.abs(determinant) < 1.0E-9D)
		{
			return null;
		}
		return new double[]{
				(e * i - f * h) / determinant, (c * h - b * i) / determinant, (b * f - c * e) / determinant,
				(f * g - d * i) / determinant, (a * i - c * g) / determinant, (c * d - a * f) / determinant,
				(d * h - e * g) / determinant, (b * g - a * h) / determinant, (a * e - b * d) / determinant};
	}

	/** A flat turn model as the flat turn renderer places it for one facing. */
	private static final class Placement
	{
		final int displayList;
		final String modelPath;
		/** Column-major transform from model space to space relative to the parent cell's minimum corner. */
		final float[] matrix;

		Placement(int displayList, String modelPath, float[] matrix)
		{
			this.displayList = displayList;
			this.modelPath = modelPath;
			this.matrix = matrix;
		}
	}

	/** A compiled bent model and the part of the arc it covers. */
	private static final class BentModel
	{
		int displayList;
		/** Arc progress of the model's first and last vertex; the model can reach a little past the arc's ends. */
		double minProgress;
		double maxProgress;
		/** Progress where the slope reaches its exit end (see {@link CurvedSlopeGeometry#getRiseFraction}). */
		double endProgress;
	}
}

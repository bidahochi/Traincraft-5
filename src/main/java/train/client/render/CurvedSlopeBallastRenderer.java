package train.client.render;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.AdvancedModelLoader;
import net.minecraftforge.client.model.IModelCustom;
import net.minecraftforge.client.model.obj.Face;
import net.minecraftforge.client.model.obj.GroupObject;
import net.minecraftforge.client.model.obj.WavefrontObject;
import org.lwjgl.opengl.GL11;
import train.client.render.models.blocks.track.DynamicBallastTextureCache;
import train.common.enums.TrackResourceLocations;
import train.common.items.BallastTypes;
import train.common.library.Info;
import train.common.library.track.CurvedSlopeGeometry;
import train.common.library.track.EnumCoreTrack;
import train.common.tile.TileTCRail;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Draws what a curved slope stands on: FoxTC's dynamic straight slope ballast, or its wooden supports when the slope
 * is laid on bridge pillars, bent along the arc.
 *
 * <p>FoxTC draws a straight slope model for facing 2 with its low end on the south edge of the first cell
 * ({@code z = 0.5}), climbing northwards (towards negative Z) over the slope's length and centred on {@code x = 0}.
 * The model is cut into short slices along its length and each slice is moved onto the arc: the distance along the
 * slope becomes the angle around the turn centre, from the start to the end of the curved rail model, and the
 * sideways offset becomes the distance from the centre. Heights are scaled so the top of the model stays just under
 * the rails at every point. The straight model whose length is closest to the arc's length is used, so its texture is
 * stretched as little as possible.</p>
 */
@SideOnly(Side.CLIENT)
final class CurvedSlopeBallastRenderer
{
	private static final int[] BALLAST_LENGTHS = {3, 6, 12, 18};
	private static final int[] SUPPORT_LENGTHS = {6, 12, 18};
	/** How far the ballast may follow the rail model past each end of the arc, as a share of the arc. */
	private static final double MAX_OVERHANG = 0.25D;
	/** Slices per block of arc. */
	private static final double SLICES_PER_BLOCK = 2.0D;
	/** Lowest share of the straight model's height used when rescaling, to keep the low end finite. */
	private static final double MIN_HEIGHT_SHARE = 0.02D;

	private static final Map<String, Integer> DISPLAY_LISTS = new HashMap<String, Integer>();
	private static final Map<String, WavefrontObject> MODELS = new HashMap<String, WavefrontObject>();

	private CurvedSlopeBallastRenderer()
	{
	}

	/**
	 * Draws the ballast or supports of one curved slope.
	 *
	 * @param context render context of the curved slope, with or without a placed rail
	 * @param core curved slope core
	 * @param facing cardinal placement facing
	 * @param center turn centre relative to the parent cell's minimum corner
	 * @param radius arc radius
	 * @param minProgress arc progress where the rail model starts
	 * @param maxProgress arc progress where the rail model ends
	 * @param endProgress progress where the slope reaches its exit end (see {@link CurvedSlopeGeometry#getRiseFraction})
	 */
	static void render(TrackRenderContext context, EnumCoreTrack core, int facing, double[] center, double radius,
			double minProgress, double maxProgress, double endProgress)
	{
		TileTCRail rail = context.railTile;
		boolean supports = rail != null && rail.hasBridgeSupport();
		ResourceLocation texture;
		int colour = 0xFFFFFF;
		if (supports)
		{
			texture = TrackResourceLocations.GetBallasetResourceLocation(BallastTypes.WOODSUPPORT);
		}
		else if (rail == null)
		{
			// Placement preview: there is no support block yet.
			texture = TrackResourceLocations.GetBallasetResourceLocation(BallastTypes.GRAVEL);
		}
		else
		{
			Block block = Block.getBlockById(rail.getBallastMaterial());
			IIcon icon = block != null ? block.getIcon(1, rail.ballastMetadata) : null;
			if (icon != null)
			{
				texture = DynamicBallastTextureCache.get(icon.getIconName());
				colour = block.colorMultiplier(rail.getWorldObj(), rail.xCoord, rail.yCoord - 1, rail.zCoord);
			}
			else
			{
				texture = DynamicBallastTextureCache.get("tc:ballast_test");
			}
		}
		if (texture == null)
		{
			return;
		}

		// The ballast covers exactly the rail model, which can end a little short of or past the arc's ends.
		double start = Math.max(-MAX_OVERHANG, Math.min(0.1D, minProgress));
		double end = Math.min(1.0D + MAX_OVERHANG, Math.max(0.9D, maxProgress));
		double arcLength = radius * CurvedSlopeGeometry.getSweep(core) * (end - start);
		// Ballast comes from the diagonal slope, which is wider than the sleepers; supports exist only straight.
		boolean diagonalModel = supports == false;
		int length = closest(supports ? SUPPORT_LENGTHS : BALLAST_LENGTHS, diagonalModel ? arcLength / Math.sqrt(2.0D) : arcLength);
		String modelPath = Info.modelPrefix + (diagonalModel ? "track/slope/45-deg/1x" : "track/slope/straight/1x")
				+ length + (supports ? "_supports.obj" : "_ballast.obj");
		// The diagonal ballast runs on past the top of its rails up to the block grid. Keep that only where the
		// curved slope's high end is diagonal: the exit of a regular 45 degree slope.
		boolean keepHighEndJoin = core.name().contains("45DEGREE") && CurvedSlopeGeometry.isReverse(core) == false;
		String key = String.format(Locale.ROOT, "%s:%s:%d:%.3f:%.3f:%.3f:%.3f:%.3f:%.4f", modelPath, core.name(), facing,
				center[0], center[1], radius, start, end, endProgress);
		Integer displayList = DISPLAY_LISTS.get(key);
		if (displayList == null)
		{
			WavefrontObject model = getModel(modelPath);
			double railLength = diagonalModel ? length * Math.sqrt(2.0D) : length;
			displayList = model != null
					? compile(model, new Mapper(railLength, core, facing, center, radius, start, end, endProgress), arcLength,
							diagonalModel, keepHighEndJoin)
					: -1;
			DISPLAY_LISTS.put(key, displayList);
		}
		if (displayList <= 0)
		{
			return;
		}

		GL11.glPushMatrix();
		GL11.glTranslated(context.x, context.y, context.z);
		Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
		if (rail != null)
		{
			GL11.glColor4f((colour >> 16 & 255) / 255.0F, (colour >> 8 & 255) / 255.0F, (colour & 255) / 255.0F, 1.0F);
		}
		else
		{
			GL11.glColor4f(context.r, context.g, context.b, context.a);
		}
		GL11.glCallList(displayList);
		GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
		GL11.glPopMatrix();
	}

	private static int closest(int[] lengths, double arcLength)
	{
		int best = lengths[0];
		for (int length : lengths)
		{
			if (Math.abs(length - arcLength) < Math.abs(best - arcLength))
			{
				best = length;
			}
		}
		return best;
	}

	private static WavefrontObject getModel(String modelPath)
	{
		if (MODELS.containsKey(modelPath))
		{
			return MODELS.get(modelPath);
		}
		WavefrontObject wavefront = null;
		try
		{
			IModelCustom model = AdvancedModelLoader.loadModel(new ResourceLocation(modelPath));
			wavefront = model instanceof WavefrontObject ? (WavefrontObject) model : null;
		}
		catch (RuntimeException missingModel)
		{
			wavefront = null;
		}
		MODELS.put(modelPath, wavefront);
		return wavefront;
	}

	/**
	 * Compiles a straight or diagonal slope model cut into slices and moved onto the arc.
	 *
	 * @param diagonal whether the model is a diagonal slope, drawn by FoxTC for facing 5 climbing towards negative
	 *        X and Z from the corner (0.5, 0.5)
	 * @param highEndJoin whether a diagonal high end gets a join up to the block grid
	 */
	private static int compile(WavefrontObject model, Mapper mapper, double arcLength, boolean diagonal, boolean highEndJoin)
	{
		// The diagonal model's own run-on past its rails follows the arc when bent and would reach into
		// neighbouring blocks, so it is cut off and the high end is rebuilt straight (see addHighEnd).
		boolean trimHighEnd = diagonal;
		double halfSqrt2 = Math.sqrt(0.5D);
		boolean mirrored = mapper.isMirrored();
		int slices = Math.max(6, (int) Math.ceil(arcLength * SLICES_PER_BLOCK));
		double sliceLength = mapper.length / slices;

		int displayList = GL11.glGenLists(1);
		GL11.glNewList(displayList, GL11.GL_COMPILE);
		// Fetched after glNewList: Angelica swaps Tessellator.instance there.
		Tessellator tessellator = Tessellator.instance;
		tessellator.startDrawing(GL11.GL_TRIANGLES);
		for (GroupObject group : model.groupObjects)
		{
			for (Face face : group.faces)
			{
				List<double[]> polygon = new ArrayList<double[]>();
				for (int i = 0; i < face.vertices.length; i++)
				{
					double u = 0.0D, v = 0.0D;
					if (face.textureCoordinates != null && face.textureCoordinates.length > i)
					{
						u = face.textureCoordinates[i].u;
						v = face.textureCoordinates[i].v;
					}
					// Distance from the low end along the slope, offset to the right of its centre line, height.
					double x = face.vertices[i].x;
					double z = face.vertices[i].z;
					double along = diagonal ? -(x + z) * halfSqrt2 : 0.5D - z;
					double side = diagonal ? (x - z) * halfSqrt2 : x;
					polygon.add(new double[]{along, side, face.vertices[i].y, u, v});
				}
				double minAlong = Double.MAX_VALUE, maxAlong = -Double.MAX_VALUE;
				for (double[] p : polygon)
				{
					minAlong = Math.min(minAlong, p[0]);
					maxAlong = Math.max(maxAlong, p[0]);
				}
				if (trimHighEnd)
				{
					maxAlong = Math.min(maxAlong, mapper.length);
					if (minAlong >= maxAlong)
					{
						continue;
					}
				}
				int first = (int) Math.floor(minAlong / sliceLength);
				int last = (int) Math.ceil(maxAlong / sliceLength);
				for (int k = first; k < Math.max(first + 1, last); k++)
				{
					List<double[]> piece = clip(clip(polygon, k * sliceLength, true), (k + 1) * sliceLength, false);
					if (piece.size() >= 3)
					{
						emit(tessellator, piece, mapper, mirrored);
					}
				}
			}
		}
		if (diagonal)
		{
			addHighEnd(tessellator, mapper, highEndJoin);
		}
		tessellator.draw();
		GL11.glEndList();
		return displayList;
	}

	/**
	 * Closes the high end of the trimmed diagonal ballast. At a diagonal high end it first runs straight on to the far
	 * corner of the block the rails end in, which is how FoxTC's diagonal slopes meet the block grid. A track ending
	 * on a block corner, or a straight high end, gets only an end face.
	 */
	private static void addHighEnd(Tessellator tessellator, Mapper mapper, boolean join)
	{
		double half = Math.sqrt(0.5D);
		double length = mapper.length;
		double[] inBottom = mapper.map(new double[]{length, -half, 0.0D, 0.0D, 0.0D});
		double[] inTop = mapper.map(new double[]{length, -half, 1.0D, 0.0D, 0.0D});
		double[] outBottom = mapper.map(new double[]{length, half, 0.0D, 0.0D, 0.0D});
		double[] outTop = mapper.map(new double[]{length, half, 1.0D, 0.0D, 0.0D});
		double[] end = mapper.map(new double[]{length, 0.0D, 0.0D, 0.0D, 0.0D});
		double[] behind = mapper.map(new double[]{length - 0.05D, 0.0D, 0.0D, 0.0D, 0.0D});
		double tangentX = end[0] - behind[0];
		double tangentZ = end[2] - behind[2];
		double tangentLength = Math.sqrt(tangentX * tangentX + tangentZ * tangentZ);
		if (tangentLength < 1.0E-9D)
		{
			return;
		}
		tangentX /= tangentLength;
		tangentZ /= tangentLength;

		double width = Math.sqrt((outTop[0] - inTop[0]) * (outTop[0] - inTop[0]) + (outTop[2] - inTop[2]) * (outTop[2] - inTop[2]));
		if (join == false)
		{
			quad(tessellator, tangentX, 0.0D, tangentZ, withUV(inBottom, 0.0D, 1.0D), withUV(inTop, 0.0D, 1.0D - inTop[1]),
					withUV(outTop, width, 1.0D - outTop[1]), withUV(outBottom, width, 1.0D));
			return;
		}

		// The run-on and its "ears", as on FoxTC's diagonal slopes: the ballast continues into the two blocks beside
		// the end of the rails and leaves out the block straight ahead, which the next track or block occupies.
		// FoxTC's 45 degree turn models end on the block corner where the next diagonal track starts.
		tangentX = tangentX > 0.0D ? half : -half;
		tangentZ = tangentZ > 0.0D ? half : -half;
		double toCenter = Math.hypot(end[0] - (Math.floor(end[0]) + 0.5D), end[2] - (Math.floor(end[2]) + 0.5D));
		double toCorner = Math.hypot(end[0] - Math.rint(end[0]), end[2] - Math.rint(end[2]));
		double cornerX;
		double cornerZ;
		double extension;
		if (toCorner < toCenter)
		{
			// The rails end on a block corner: the block ahead starts there, the ears fill half of the side blocks.
			cornerX = Math.rint(end[0]);
			cornerZ = Math.rint(end[2]);
			extension = (cornerX - end[0]) * tangentX + (cornerZ - end[2]) * tangentZ + half;
		}
		else
		{
			// The rails end near a block centre: the ballast runs on to that block's far corner.
			cornerX = Math.floor(end[0]) + (tangentX > 0.0D ? 1.0D : 0.0D);
			cornerZ = Math.floor(end[2]) + (tangentZ > 0.0D ? 1.0D : 0.0D);
			extension = (cornerX - end[0]) * tangentX + (cornerZ - end[2]) * tangentZ;
		}
		double top = (inTop[1] + outTop[1]) / 2.0D;
		List<double[]> runOn = new ArrayList<double[]>();
		runOn.add(new double[]{inBottom[0], inBottom[2]});
		runOn.add(new double[]{outBottom[0], outBottom[2]});
		runOn.add(new double[]{outBottom[0] + tangentX * extension, outBottom[2] + tangentZ * extension});
		runOn.add(new double[]{inBottom[0] + tangentX * extension, inBottom[2] + tangentZ * extension});
		double signX = tangentX > 0.0D ? 1.0D : -1.0D;
		double signZ = tangentZ > 0.0D ? 1.0D : -1.0D;
		// Leave out the block ahead: split into the part behind its X face and the part behind its Z face.
		List<double[]> beside = clipHalfPlane(runOn, signX, 0.0D, signX * cornerX);
		List<double[]> other = clipHalfPlane(clipHalfPlane(runOn, -signX, 0.0D, -signX * cornerX), 0.0D, signZ, signZ * cornerZ);
		for (List<double[]> piece : new List[]{beside, other})
		{
			if (piece.size() >= 3)
			{
				addPrism(tessellator, piece, top, end, tangentX, tangentZ);
			}
		}
	}

	/**
	 * Adds an upright prism from the ground to {@code top} over a convex outline, without the face on the line where
	 * it meets the end of the curved ballast.
	 */
	private static void addPrism(Tessellator tessellator, List<double[]> outline, double top, double[] end, double tangentX, double tangentZ)
	{
		double centroidX = 0.0D, centroidZ = 0.0D;
		for (double[] p : outline)
		{
			centroidX += p[0] / outline.size();
			centroidZ += p[1] / outline.size();
		}
		for (int i = 1; i + 1 < outline.size(); i++)
		{
			double[] a = outline.get(0), b = outline.get(i), c = outline.get(i + 1);
			quad(tessellator, 0.0D, 1.0D, 0.0D, new double[]{a[0], top, a[1], a[0], a[1]}, new double[]{b[0], top, b[1], b[0], b[1]},
					new double[]{c[0], top, c[1], c[0], c[1]}, new double[]{c[0], top, c[1], c[0], c[1]});
		}
		for (int i = 0; i < outline.size(); i++)
		{
			double[] a = outline.get(i), b = outline.get((i + 1) % outline.size());
			double alongA = (a[0] - end[0]) * tangentX + (a[1] - end[2]) * tangentZ;
			double alongB = (b[0] - end[0]) * tangentX + (b[1] - end[2]) * tangentZ;
			if (Math.abs(alongA) < 1.0E-4D && Math.abs(alongB) < 1.0E-4D)
			{
				continue;
			}
			double edgeLength = Math.hypot(b[0] - a[0], b[1] - a[1]);
			if (edgeLength < 1.0E-6D)
			{
				continue;
			}
			double outX = (a[0] + b[0]) / 2.0D - centroidX;
			double outZ = (a[1] + b[1]) / 2.0D - centroidZ;
			quad(tessellator, outX, 0.0D, outZ, new double[]{a[0], 0.0D, a[1], 0.0D, 1.0D}, new double[]{a[0], top, a[1], 0.0D, 1.0D - top},
					new double[]{b[0], top, b[1], edgeLength, 1.0D - top}, new double[]{b[0], 0.0D, b[1], edgeLength, 1.0D});
		}
	}

	/** Keeps the part of a convex XZ polygon where {@code normalX * x + normalZ * z <= limit}. */
	private static List<double[]> clipHalfPlane(List<double[]> polygon, double normalX, double normalZ, double limit)
	{
		List<double[]> result = new ArrayList<double[]>();
		for (int i = 0; i < polygon.size(); i++)
		{
			double[] a = polygon.get(i);
			double[] b = polygon.get((i + 1) % polygon.size());
			double da = normalX * a[0] + normalZ * a[1] - limit;
			double db = normalX * b[0] + normalZ * b[1] - limit;
			if (da <= 0.0D)
			{
				result.add(a);
			}
			if ((da <= 0.0D) != (db <= 0.0D))
			{
				double t = da / (da - db);
				result.add(new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
			}
		}
		return result;
	}


	private static double[] withUV(double[] point, double u, double v)
	{
		return new double[]{point[0], point[1], point[2], u, v};
	}

	/** Adds a planar quad as two triangles, wound so that it faces the given outward direction. */
	private static void quad(Tessellator tessellator, double outX, double outY, double outZ,
			double[] a, double[] b, double[] c, double[] d)
	{
		double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
		double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
		double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
		if (nx * outX + ny * outY + nz * outZ < 0.0D)
		{
			double[] swap = b;
			b = d;
			d = swap;
			nx = -nx;
			ny = -ny;
			nz = -nz;
		}
		double n = Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (n < 1.0E-12D)
		{
			return;
		}
		tessellator.setNormal((float) (nx / n), (float) (ny / n), (float) (nz / n));
		for (double[] p : new double[][]{a, b, c, a, c, d})
		{
			tessellator.addVertexWithUV(p[0], p[1], p[2], p[3], p[4]);
		}
	}

	/** Keeps the part of a polygon on one side of the plane {@code along = limit}. */
	private static List<double[]> clip(List<double[]> polygon, double limit, boolean keepAbove)
	{
		List<double[]> result = new ArrayList<double[]>();
		for (int i = 0; i < polygon.size(); i++)
		{
			double[] a = polygon.get(i);
			double[] b = polygon.get((i + 1) % polygon.size());
			boolean aInside = keepAbove ? a[0] >= limit : a[0] <= limit;
			boolean bInside = keepAbove ? b[0] >= limit : b[0] <= limit;
			if (aInside)
			{
				result.add(a);
			}
			if (aInside != bInside)
			{
				double t = (limit - a[0]) / (b[0] - a[0]);
				double[] crossing = new double[a.length];
				for (int j = 0; j < a.length; j++)
				{
					crossing[j] = a[j] + (b[j] - a[j]) * t;
				}
				crossing[0] = limit;
				result.add(crossing);
			}
		}
		return result;
	}

	/** Adds a convex polygon on the arc as a triangle fan. */
	private static void emit(Tessellator tessellator, List<double[]> polygon, Mapper mapper, boolean mirrored)
	{
		double[][] points = new double[polygon.size()][];
		for (int i = 0; i < points.length; i++)
		{
			points[i] = mapper.map(polygon.get(i));
		}
		for (int i = 1; i + 1 < points.length; i++)
		{
			double[] a = points[0];
			double[] b = mirrored ? points[i + 1] : points[i];
			double[] c = mirrored ? points[i] : points[i + 1];
			double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
			double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
			double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
			double n = Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (n < 1.0E-12D)
			{
				continue;
			}
			tessellator.setNormal((float) (nx / n), (float) (ny / n), (float) (nz / n));
			tessellator.addVertexWithUV(a[0], a[1], a[2], a[3], a[4]);
			tessellator.addVertexWithUV(b[0], b[1], b[2], b[3], b[4]);
			tessellator.addVertexWithUV(c[0], c[1], c[2], c[3], c[4]);
		}
	}

	/**
	 * Moves points of a slope model, given as (along from the low end, side, height, u, v), onto the arc. The model's
	 * rails run from along 0 to {@code length}; anything past that continues beyond the end of the rails.
	 */
	private static final class Mapper
	{
		final double length;
		private final EnumCoreTrack core;
		private final double[] center;
		private final double radius;
		private final boolean right;
		private final boolean reverse;
		private final double sweep;
		private final double rise;
		private final double startAngle;
		private final double turningSign;
		private final double start;
		private final double end;
		private final double endProgress;

		Mapper(double length, EnumCoreTrack core, int facing, double[] center, double radius, double start, double end,
				double endProgress)
		{
			this.endProgress = endProgress;
			this.length = length;
			this.core = core;
			this.center = center;
			this.radius = radius;
			this.right = CurvedSlopeGeometry.isRightHanded(core);
			this.reverse = CurvedSlopeGeometry.isReverse(core);
			this.sweep = CurvedSlopeGeometry.getSweep(core);
			this.rise = CurvedSlopeGeometry.getRise(core);
			this.startAngle = CurvedSlopeGeometry.getStartAngle(facing, right);
			this.turningSign = CurvedSlopeGeometry.getTurningSign(facing, right);
			this.start = start;
			this.end = end;
		}

		double[] map(double[] p)
		{
			double share = p[0] / length;
			// The model's low end goes to the arc's low end: its entry, or its exit for a reverse slope.
			double progress = reverse ? end - share * (end - start) : start + share * (end - start);
			double side = reverse ? -p[1] : p[1];
			// Past either end of the arc the rails run straight on, so the ballast does too.
			double onArc = Math.max(0.0D, Math.min(1.0D, progress));
			double straightOn = radius * Math.tan((progress - onArc) * sweep);
			double angle = startAngle + turningSign * sweep * onArc;
			double cos = Math.cos(angle), sin = Math.sin(angle);
			// The centre is on the right of a right-handed turn, so its right side is nearer the centre.
			double distance = right ? radius - side : radius + side;
			// The model's top rises evenly to one block; rescale it to the rails' height at this point.
			double railHeight = rise * CurvedSlopeGeometry.getRiseFraction(core, progress, endProgress);
			double modelHeight = Math.max(MIN_HEIGHT_SHARE, Math.min(1.0D, share));
			return new double[]{center[0] + cos * distance - turningSign * sin * straightOn, p[2] * railHeight / modelHeight,
					center[1] + sin * distance + turningSign * cos * straightOn, p[3], p[4]};
		}

		/** Whether the mapping reverses the orientation of the straight model's (along, side) plane. */
		boolean isMirrored()
		{
			double[] o = map(new double[]{length / 2.0D, 0.0D, 0.0D, 0.0D, 0.0D});
			double[] a = map(new double[]{length / 2.0D + 0.01D, 0.0D, 0.0D, 0.0D, 0.0D});
			double[] s = map(new double[]{length / 2.0D, 0.01D, 0.0D, 0.0D, 0.0D});
			// Straight model frame for facing 2: along = -z, side = +x, whose (x, z) determinant is +1.
			double determinant = (a[0] - o[0]) * (s[2] - o[2]) - (s[0] - o[0]) * (a[2] - o[2]);
			return determinant < 0.0D;
		}
	}
}

package train.common.library.track;

import java.util.ArrayList;
import java.util.List;

import train.common.items.TCRailTypes;
import train.common.tile.TileTCRail;

/**
 * Geometry shared by every curved slope: a regular 90 or 45 degree turn whose ride height climbs linearly with the
 * angle travelled around the turn centre, from the entry edge of the parent cell up to the full rise at the exit.
 *
 * <p>A curved slope reuses the placement footprint, radius, centre and model of the flat turn it is derived from.
 * Every turn enters its parent cell through the middle of the edge facing against the placement direction, so the
 * whole arc follows from the parent cell, the placement facing, the handedness and the radius. That also holds for
 * curved slopes placed by Traincraft CE, which lets converted worlds keep their tracks.</p>
 */
public final class CurvedSlopeGeometry
{
	/** Full rise of a regular curved slope, in blocks. */
	public static final double FULL_RISE = 1.0D;
	/** Rise of a half-height curved slope, in blocks. */
	public static final double HALF_RISE = 0.5D;
	/** Radius of the 9x9 curved slope Traincraft CE placed; FoxTC has no flat 9x9 turn. */
	public static final double LEGACY_9X_RADIUS = 8.5D;

	/** Cardinal facing to travel direction X/Z: 0 south, 1 west, 2 north, 3 east. */
	private static final double[][] DIRECTIONS = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};

	private static final String CURVED_SLOPE = "_CURVED_SLOPE";
	private static final String HALF_HEIGHT_CURVED_SLOPE = "_HALF_HEIGHT_CURVED_SLOPE";

	private CurvedSlopeGeometry()
	{
	}

	/**
	 * @param core core to classify, or {@code null}
	 * @return whether the core is a curved slope of any size or height
	 */
	public static boolean isCurvedSlope(EnumCoreTrack core)
	{
		return core != null && TCRailTypes.RailTypes.CURVED_SLOPE.equals(core.getRailType());
	}

	/**
	 * @param core curved slope core
	 * @return whether this is the Traincraft CE 9x9 curved slope kept for converted worlds
	 */
	public static boolean isLegacy9x(EnumCoreTrack core)
	{
		return isCurvedSlope(core) && core.name().startsWith("CORE_9X_");
	}

	/**
	 * @param core curved slope core
	 * @return whether the slope climbs half a block instead of a full block
	 */
	public static boolean isHalfHeight(EnumCoreTrack core)
	{
		return isCurvedSlope(core) && core.name().contains(HALF_HEIGHT_CURVED_SLOPE);
	}

	/**
	 * A reverse curved slope is a 45 degree slope that rises from its diagonal end towards its straight end. It is
	 * still placed from the straight end, which is therefore the high end.
	 *
	 * @param core curved slope core
	 * @return whether the slope rises towards its entry instead of its exit
	 */
	public static boolean isReverse(EnumCoreTrack core)
	{
		return isCurvedSlope(core) && core.name().contains("_REVERSE_");
	}

	/**
	 * Converts progress along the arc into the share of the rise reached there.
	 *
	 * @param core curved slope core
	 * @param progress progress from {@link #getProgress}, 0 at the entry edge and 1 at the exit
	 * @return share of the rise, 0 at the low end and 1 at the high end
	 */
	public static double getRiseFraction(EnumCoreTrack core, double progress)
	{
		return getRiseFraction(core, progress, 1.0D);
	}

	/**
	 * Same as {@link #getRiseFraction(EnumCoreTrack, double)}, for a rail model whose diagonal end lies a little short
	 * of the arc's end: the slope then reaches its high (or, if reverse, its low) end where the model ends.
	 *
	 * @param core curved slope core
	 * @param progress progress along the arc, unclamped
	 * @param endProgress progress where the slope reaches its exit end, at most 1
	 * @return share of the rise, between 0 and 1
	 */
	public static double getRiseFraction(EnumCoreTrack core, double progress, double endProgress)
	{
		double share = Math.max(0.0D, Math.min(1.0D, progress / endProgress));
		return isReverse(core) ? 1.0D - share : share;
	}

	/**
	 * @param core curved slope core
	 * @return total rise over the whole arc, in blocks
	 */
	public static double getRise(EnumCoreTrack core)
	{
		return isHalfHeight(core) ? HALF_RISE : FULL_RISE;
	}

	/**
	 * @param core curved slope core
	 * @return angle swept by the arc, in radians
	 */
	public static double getSweep(EnumCoreTrack core)
	{
		return core.name().contains("45DEGREE") ? Math.PI / 4.0D : Math.PI / 2.0D;
	}

	/**
	 * Left-handed cores end in {@code _L}; right-handed and neutral cores turn right, as the flat turn renderers do.
	 *
	 * @param core curved slope core
	 * @return whether the arc turns right relative to the placement facing
	 */
	public static boolean isRightHanded(EnumCoreTrack core)
	{
		return core.name().endsWith("_L") == false;
	}

	/**
	 * Maps a curved slope core to the flat turn core with the same footprint, placement routine and handedness.
	 * Any other core is returned unchanged. The legacy 9x9 core has no flat equivalent and is returned unchanged.
	 *
	 * @param core core to map
	 * @return flat turn core used for placement and footprint lookups
	 */
	public static EnumCoreTrack getPlacementCore(EnumCoreTrack core)
	{
		if (isCurvedSlope(core) == false || isLegacy9x(core))
		{
			return core;
		}
		return getFlatTurnCore(core);
	}

	/**
	 * Maps a curved slope core to the flat turn core whose model is bent into the slope. The legacy 9x9 slope bends
	 * the 10x10 model inwards by one block.
	 *
	 * @param core curved slope core
	 * @return handed flat turn core supplying the model; a neutral core resolves to the right-handed turn
	 */
	public static EnumCoreTrack getModelCore(EnumCoreTrack core)
	{
		EnumCoreTrack flat = isLegacy9x(core)
				? EnumCoreTrack.valueOf(core.name().replace("CORE_9X" + CURVED_SLOPE, "CORE_10X_TURN"))
				: getFlatTurnCore(core);
		return flat.isLeftRightCore() ? flat : flat.getLeftRightVariant(false);
	}

	private static EnumCoreTrack getFlatTurnCore(EnumCoreTrack core)
	{
		return EnumCoreTrack.valueOf(core.name().replace("_REVERSE", "")
				.replace(HALF_HEIGHT_CURVED_SLOPE, "_TURN").replace(CURVED_SLOPE, "_TURN"));
	}

	/**
	 * Returns the Shift+Scroll family of a flat turn or curved slope: the flat turn, its full- and half-height curved
	 * slopes and, for 45 degree turns, the slopes rising from the diagonal end.
	 *
	 * @param core neutral (not left- or right-handed) core of the held track
	 * @return family cores in scroll order, or {@code null} when the core belongs to no such family
	 */
	public static List<EnumCoreTrack> getScrollFamily(EnumCoreTrack core)
	{
		if (core == null || core.isLeftRightCore() || isLegacy9x(core))
		{
			return null;
		}
		String fullHeight;
		if (isCurvedSlope(core))
		{
			fullHeight = core.name().replace("_REVERSE", "").replace(HALF_HEIGHT_CURVED_SLOPE, CURVED_SLOPE);
		}
		else if (TCRailTypes.RailTypes.TURN.equals(core.getRailType()) || TCRailTypes.RailTypes.DIAGONALTURN.equals(core.getRailType()))
		{
			fullHeight = core.name().replace("_TURN", CURVED_SLOPE);
		}
		else
		{
			return null;
		}
		List<EnumCoreTrack> family = new ArrayList<EnumCoreTrack>();
		try
		{
			family.add(EnumCoreTrack.valueOf(fullHeight.replace(CURVED_SLOPE, "_TURN")));
			family.add(EnumCoreTrack.valueOf(fullHeight));
			family.add(EnumCoreTrack.valueOf(fullHeight.replace(CURVED_SLOPE, HALF_HEIGHT_CURVED_SLOPE)));
			if (fullHeight.contains("45DEGREE"))
			{
				family.add(EnumCoreTrack.valueOf(fullHeight.replace(CURVED_SLOPE, "_REVERSE" + CURVED_SLOPE)));
				family.add(EnumCoreTrack.valueOf(fullHeight.replace(CURVED_SLOPE, "_REVERSE" + HALF_HEIGHT_CURVED_SLOPE)));
			}
		}
		catch (IllegalArgumentException noCurvedSlope)
		{
			return null;
		}
		return family;
	}

	/**
	 * Returns the radius the flat turn placement routines use, for renders that have no placed tile such as the
	 * placement preview.
	 *
	 * @param core curved slope core
	 * @return arc radius in blocks
	 */
	public static double getRadius(EnumCoreTrack core)
	{
		if (isLegacy9x(core))
		{
			return LEGACY_9X_RADIUS;
		}
		switch (getFlatTurnCore(core))
		{
			case CORE_1X_TURN: case CORE_1X_TURN_L: case CORE_1X_TURN_R: return 0.5D;
			case CORE_3X_TURN: case CORE_3X_TURN_L: case CORE_3X_TURN_R: return 2.5D;
			case CORE_5X_TURN: case CORE_5X_TURN_L: case CORE_5X_TURN_R: return 4.5D;
			case CORE_10X_TURN: case CORE_10X_TURN_L: case CORE_10X_TURN_R: return 9.5D;
			case CORE_16X_TURN: case CORE_16X_TURN_L: case CORE_16X_TURN_R: return 15.5D;
			case CORE_29X_TURN: case CORE_29X_TURN_L: case CORE_29X_TURN_R: return 28.5D;
			case CORE_32X_TURN: case CORE_32X_TURN_L: case CORE_32X_TURN_R: return 31.5D;
			case CORE_3X4_45DEGREE_TURN: case CORE_3X4_45DEGREE_TURN_L: case CORE_3X4_45DEGREE_TURN_R: return 3.75D;
			case CORE_3X6_45DEGREE_TURN: case CORE_3X6_45DEGREE_TURN_L: case CORE_3X6_45DEGREE_TURN_R: return 8.49D;
			case CORE_4X8_45DEGREE_TURN: case CORE_4X8_45DEGREE_TURN_L: case CORE_4X8_45DEGREE_TURN_R: return 10.89D;
			case CORE_5X11_45DEGREE_TURN: case CORE_5X11_45DEGREE_TURN_L: case CORE_5X11_45DEGREE_TURN_R: return 15.69D;
			case CORE_9X20_45DEGREE_TURN: case CORE_9X20_45DEGREE_TURN_L: case CORE_9X20_45DEGREE_TURN_R: return 27.85D;
			case CORE_10x22_45DEGREE_TURN: case CORE_10x22_45DEGREE_TURN_L: case CORE_10x22_45DEGREE_TURN_R: return 30.22D;
			default: return 0.5D;
		}
	}

	/**
	 * Stores the slope parameters on a freshly placed parent rail. Movement and rendering derive everything else from
	 * the rail's turn centre, radius and facing.
	 *
	 * @param rail placed parent rail of the curved slope
	 * @param core curved slope core of the placed definition
	 */
	public static void initializeParent(TileTCRail rail, EnumCoreTrack core)
	{
		double arcLength = rail.r * getSweep(core);
		rail.slopeHeight = getRise(core);
		rail.slopeLength = arcLength;
		rail.slopeAngle = arcLength > 0.0D ? Math.atan(rail.slopeHeight / arcLength) : 0.0D;
	}

	/**
	 * Returns the height above the rail cell's base at which a point on the curved slope rides.
	 *
	 * @param rail parent rail of the curved slope
	 * @param x world X coordinate
	 * @param z world Z coordinate
	 * @return height in blocks between 0 and the slope's rise
	 */
	public static double getHeight(TileTCRail rail, double x, double z)
	{
		EnumCoreTrack core = rail.getCoreType();
		if (isCurvedSlope(core) == false)
		{
			return 0.0D;
		}
		return getRise(core) * getRiseFraction(core,
				getProgress(x, z, rail.cx, rail.cz, rail.getBlockMetadata(), isRightHanded(core), getSweep(core)));
	}

	/**
	 * Returns how far around the arc a point lies, as a fraction of the whole sweep.
	 *
	 * @param x point X coordinate
	 * @param z point Z coordinate
	 * @param centerX turn centre X coordinate, in the same space as the point
	 * @param centerZ turn centre Z coordinate, in the same space as the point
	 * @param facing cardinal placement facing of the parent rail
	 * @param rightHanded whether the arc turns right relative to the facing
	 * @param sweep angle swept by the whole arc, in radians
	 * @return 0 at the entry edge, 1 at the exit, clamped outside the arc
	 */
	public static double getProgress(double x, double z, double centerX, double centerZ, int facing, boolean rightHanded, double sweep)
	{
		return Math.max(0.0D, Math.min(1.0D, getUnclampedProgress(x, z, centerX, centerZ, facing, rightHanded, sweep)));
	}

	/**
	 * Same as {@link #getProgress}, but negative before the entry edge and above 1 past the exit.
	 */
	public static double getUnclampedProgress(double x, double z, double centerX, double centerZ, int facing, boolean rightHanded, double sweep)
	{
		double travelled = wrap(Math.atan2(z - centerZ, x - centerX) - getStartAngle(facing, rightHanded))
				* getTurningSign(facing, rightHanded);
		return travelled / sweep;
	}

	/**
	 * Returns the unit vector from the entry point towards the turn centre.
	 *
	 * @param facing cardinal placement facing
	 * @param rightHanded whether the arc turns right relative to the facing
	 * @return X and Z of the vector
	 */
	public static double[] getSide(int facing, boolean rightHanded)
	{
		double[] direction = DIRECTIONS[facing & 3];
		return rightHanded ? new double[]{-direction[1], direction[0]} : new double[]{direction[1], -direction[0]};
	}

	/**
	 * Returns the angle, as {@code atan2(z, x)}, of the radius from the turn centre to the entry point.
	 *
	 * @param facing cardinal placement facing
	 * @param rightHanded whether the arc turns right relative to the facing
	 * @return angle in radians
	 */
	public static double getStartAngle(int facing, boolean rightHanded)
	{
		double[] side = getSide(facing, rightHanded);
		return Math.atan2(-side[1], -side[0]);
	}

	/**
	 * Returns the sign by which the {@code atan2} angle around the centre changes while travelling along the arc.
	 *
	 * @param facing cardinal placement facing
	 * @param rightHanded whether the arc turns right relative to the facing
	 * @return 1 or -1
	 */
	public static double getTurningSign(int facing, boolean rightHanded)
	{
		double[] direction = DIRECTIONS[facing & 3];
		double[] side = getSide(facing, rightHanded);
		// Cross product of the entry radius (centre to entry point) with the travel direction.
		return Math.signum(-side[0] * direction[1] + side[1] * direction[0]);
	}

	/**
	 * Returns the turn centre relative to the parent cell's minimum corner, as the flat turn placement routines put it.
	 *
	 * @param core curved slope core
	 * @param facing cardinal placement facing
	 * @return relative centre X and Z
	 */
	public static double[] getRelativeCenter(EnumCoreTrack core, int facing)
	{
		double[] direction = DIRECTIONS[facing & 3];
		double[] side = getSide(facing, isRightHanded(core));
		double radius = getRadius(core);
		return new double[]{0.5D - 0.5D * direction[0] + radius * side[0], 0.5D - 0.5D * direction[1] + radius * side[1]};
	}

	private static double wrap(double angle)
	{
		while (angle <= -Math.PI)
		{
			angle += 2.0D * Math.PI;
		}
		while (angle > Math.PI)
		{
			angle -= 2.0D * Math.PI;
		}
		return angle;
	}
}

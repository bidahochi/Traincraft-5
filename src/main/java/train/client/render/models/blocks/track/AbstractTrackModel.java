package train.client.render.models.blocks.track;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import train.common.library.Info;
import train.common.tile.TileTCRail;

@SideOnly(Side.CLIENT)
public abstract class AbstractTrackModel
{
    public final int getRailDirection(TileTCRail tcRail)
    {
        return tcRail.getWorldObj().getBlockMetadata(tcRail.xCoord, tcRail.yCoord, tcRail.zCoord);
    }

    protected static int getDisplayList(String modelPath)
    {
        return TrackDisplayListCache.get(Info.modelPrefix + modelPath);
    }

    /**
     * Draws a cached model display list. Curved slopes intercept this call to reuse a flat turn's placement transforms
     * while drawing a bent copy of its model.
     *
     * @param displayList display list to draw
     */
    protected static void callList(int displayList)
    {
        TrackDisplayListInterceptor.callList(displayList);
    }
}

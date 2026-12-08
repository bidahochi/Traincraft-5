package train.common.api;

import net.minecraft.nbt.NBTTagCompound;
import train.common.core.handlers.TrainHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Maintains saved coupling identities separately from loaded partner objects.
 *
 * <p>Each rolling-stock entity has two coupling slots. A slot records the
 * partner's persistent Minecraft UUID; its cached object is usable only while
 * that entity remains loaded. Legacy numeric train IDs are retained until a
 * unique, reciprocal partner can be identified. Missing or ambiguous partners
 * remain pending instead of being replaced by stock with a reused numeric ID.</p>
 *
 * <p>Coupling mutations and world lookups belong on the server thread. This
 * class never loads chunks to find a partner.</p>
 */
public final class RollingStockCouplings
{
    private RollingStockCouplings()
    {
    }

    private static UUID getPartnerId(AbstractTrains stock, int slot)
    {
        return slot == 1 ? stock.Link1UUID : stock.Link2UUID;
    }

    private static double getLegacyPartnerId(AbstractTrains stock, int slot)
    {
        return slot == 1 ? stock.Link1 : stock.Link2;
    }

    private static EntityRollingStock getLoadedPartner(AbstractTrains stock, int slot)
    {
        return slot == 1 ? stock.cartLinked1 : stock.cartLinked2;
    }

    /** Old saves use zero for an empty slot and minus one for a reset slot. */
    private static boolean hasLegacyId(double legacyId)
    {
        return Double.isFinite(legacyId) && (legacyId != 0) && (legacyId != -1);
    }

    /**
     * Returns whether slot 1 or 2 is reserved, including a partner that is unloaded.
     * Pending saved references must not be overwritten by a new coupling.
     */
    public static boolean hasLink(AbstractTrains stock, int slot)
    {
        return (getPartnerId(stock, slot) != null) || hasLegacyId(getLegacyPartnerId(stock, slot));
    }

    /**
     * Matches an established identity without consulting recyclable numeric IDs.
     * A live object reference is accepted for stock not yet migrated to UUIDs.
     */
    private static boolean references(AbstractTrains stock, int slot, AbstractTrains partner)
    {
        UUID partnerId = getPartnerId(stock, slot);
        if (partnerId != null)
        {
            return partnerId.equals(partner.getUniqueID());
        }
        return getLoadedPartner(stock, slot) == partner;
    }

    /** Returns whether either slot identifies the other stock, excluding self-links. */
    public static boolean references(AbstractTrains stock, AbstractTrains partner)
    {
        return (stock != partner) && (references(stock, 1, partner) || references(stock, 2, partner));
    }

    /**
     * Assigns a loaded partner to slot 1 or 2 and records its persistent identity.
     * The caller must reserve a free slot and assign the reciprocal slot as part
     * of the same coupling operation. Numeric IDs remain for legacy diagnostics.
     * Self-coupling requests are ignored without changing either slot.
     */
    public static void setLink(AbstractTrains stock, int slot, EntityRollingStock partner)
    {
        if (stock == partner)
        {
            return;
        }
        if (slot == 1)
        {
            stock.Link1UUID = partner.getUniqueID();
            stock.Link1 = partner.getUniqueTrainID();
            stock.cartLinked1 = partner;
        }
        else
        {
            stock.Link2UUID = partner.getUniqueID();
            stock.Link2 = partner.getUniqueTrainID();
            stock.cartLinked2 = partner;
        }
        stock.isAttached = true;
    }

    /** Clears one saved slot and invalidates consist membership derived from it. */
    private static void clearLink(AbstractTrains stock, int slot)
    {
        if (slot == 1)
        {
            stock.Link1UUID = null;
            stock.Link1 = 0;
            stock.cartLinked1 = null;
        }
        else
        {
            stock.Link2UUID = null;
            stock.Link2 = 0;
            stock.cartLinked2 = null;
        }
        stock.isAttached = hasLink(stock, 1) || hasLink(stock, 2);
        if (stock instanceof EntityRollingStock)
        {
            EntityRollingStock rollingStock = (EntityRollingStock) stock;
            if (rollingStock.RollingStock != null)
            {
                rollingStock.RollingStock.clear();
            }
            invalidateConsist(rollingStock);
        }
    }

    /**
     * Disconnects only the slots identifying these two partners on both sides.
     * Slot numbers need not match; each stock's other coupling remains intact.
     * Derived consist caches are invalidated for the changed slots.
     */
    public static void disconnect(AbstractTrains firstStock, AbstractTrains secondStock)
    {
        for (int slot = 1; slot <= 2; slot++)
        {
            if (references(firstStock, slot, secondStock))
            {
                clearLink(firstStock, slot);
            }
            if (references(secondStock, slot, firstStock))
            {
                clearLink(secondStock, slot);
            }
        }
    }

    /**
     * Clears both couplings and the coupling interaction state for this stock.
     * Loaded partners are disconnected reciprocally. An unloaded partner keeps
     * its saved reference until it returns and observes that this stock no longer
     * references it. Chunk unloading itself must not call this operation.
     */
    public static void unlinkAll(EntityRollingStock stock)
    {
        // Refresh cached objects so cleanup reaches a partner reloaded in another chunk.
        if ((stock.worldObj != null) && (stock.worldObj.isRemote == false) && (stock.boundingBox != null))
        {
            resolveLinks(stock);
        }
        EntityRollingStock firstPartner = stock.cartLinked1;
        EntityRollingStock secondPartner = stock.cartLinked2;
        if (firstPartner != null)
        {
            disconnect(stock, firstPartner);
        }
        if ((secondPartner != null) && (secondPartner != firstPartner))
        {
            disconnect(stock, secondPartner);
        }
        clearLink(stock, 1);
        clearLink(stock, 2);
        stock.isAttaching = false;
    }

    /**
     * Refreshes invalid partner objects and lazily migrates legacy saved links.
     * Valid cached pairs take the fast path without a neighbor scan. Otherwise,
     * only nearby loaded entities are considered; missing partners retain their
     * saved identities and are retried on subsequent server ticks.
     */
    public static void resolveLinks(EntityRollingStock stock)
    {
        boolean requiresResolution = false;
        for (int slot = 1; slot <= 2; slot++)
        {
            EntityRollingStock cachedPartner = getLoadedPartner(stock, slot);
            if (hasLink(stock, slot) == false)
            {
                if (cachedPartner != null)
                {
                    requiresResolution = true;
                }
                continue;
            }
            if ((getPartnerId(stock, slot) == null) || (cachedPartner == null) || cachedPartner.isDead
                    || (cachedPartner.worldObj != stock.worldObj)
                    || (references(stock, slot, cachedPartner) == false)
                    || (stock.worldObj.getEntityByID(cachedPartner.getEntityId()) != cachedPartner)
                    || (findReciprocalSlot(cachedPartner, stock) == 0))
            {
                requiresResolution = true;
            }
        }
        if (requiresResolution == false)
        {
            return;
        }

        // Search beyond normal coupling distance so a separating pair can be cleaned up.
        double horizontalSearchBlocks = 32;
        double verticalSearchBlocks = 16;
        List<EntityRollingStock> loadedNeighbors = new ArrayList<EntityRollingStock>();
        List<?> nearbyEntities = stock.worldObj.getEntitiesWithinAABBExcludingEntity(stock,
                stock.boundingBox.expand(horizontalSearchBlocks, verticalSearchBlocks, horizontalSearchBlocks));
        for (Object entity : nearbyEntities)
        {
            if (entity instanceof EntityRollingStock)
            {
                EntityRollingStock candidate = (EntityRollingStock) entity;
                if ((candidate.isDead == false) && (candidate.worldObj == stock.worldObj)
                        && (stock.worldObj.getEntityByID(candidate.getEntityId()) == candidate))
                {
                    loadedNeighbors.add(candidate);
                }
            }
        }
        resolveLoadedLinks(stock, loadedNeighbors);
    }

    /**
     * Resolves both slots against a snapshot of nearby, currently loaded stock.
     * UUID matches take precedence. Numeric-only saves migrate only when both
     * directions identify one partner; ambiguous old references remain pending.
     * Cached-object changes invalidate consist membership before it is reused.
     */
    private static void resolveLoadedLinks(EntityRollingStock stock, List<EntityRollingStock> loadedNeighbors)
    {
        for (int slot = 1; slot <= 2; slot++)
        {
            EntityRollingStock cachedPartner = getLoadedPartner(stock, slot);
            if ((cachedPartner != null) && ((loadedNeighbors.contains(cachedPartner) == false)
                    || cachedPartner.isDead || (references(stock, slot, cachedPartner) == false)))
            {
                setCachedPartner(stock, slot, null);
            }
            if (hasLink(stock, slot) == false)
            {
                setCachedPartner(stock, slot, null);
                continue;
            }

            UUID partnerId = getPartnerId(stock, slot);
            if (partnerId != null)
            {
                for (EntityRollingStock candidate : loadedNeighbors)
                {
                    if ((candidate == stock) || candidate.isDead || (partnerId.equals(candidate.getUniqueID()) == false))
                    {
                        continue;
                    }
                    // A loaded partner that forgot this stock was uncoupled while it was away.
                    if ((findReciprocalSlot(candidate, stock) == 0) && (hasLegacyReference(candidate, stock) == false))
                    {
                        clearLink(stock, slot);
                    }
                    else
                    {
                        setCachedPartner(stock, slot, candidate);
                    }
                    break;
                }
                // Never fall back from a missing UUID to a recycled numeric identity.
                continue;
            }

            // A live reciprocal pair is stronger evidence than duplicate legacy numbers.
            cachedPartner = getLoadedPartner(stock, slot);
            if (cachedPartner != null)
            {
                int reciprocalSlot = findReciprocalSlot(cachedPartner, stock);
                if (reciprocalSlot != 0)
                {
                    setLink(stock, slot, cachedPartner);
                    setLink(cachedPartner, reciprocalSlot, stock);
                }
                continue;
            }

            EntityRollingStock matchingPartner = null;
            int matchingPartnerSlot = 0;
            int otherSlot = slot == 1 ? 2 : 1;
            for (EntityRollingStock candidate : loadedNeighbors)
            {
                if ((candidate == stock) || candidate.isDead || (candidate.uniqueID != getLegacyPartnerId(stock, slot)))
                {
                    continue;
                }
                if (references(stock, otherSlot, candidate))
                {
                    continue;
                }
                int reciprocalSlot = findReciprocalSlot(candidate, stock);
                if (reciprocalSlot == 0)
                {
                    continue;
                }
                if (hasUnambiguousReverseLink(candidate, reciprocalSlot, stock, loadedNeighbors) == false)
                {
                    continue;
                }
                if (matchingPartner != null)
                {
                    // Two reciprocal candidates cannot be distinguished from this old save.
                    matchingPartner = null;
                    break;
                }
                matchingPartner = candidate;
                matchingPartnerSlot = reciprocalSlot;
            }
            if (matchingPartner != null)
            {
                setLink(stock, slot, matchingPartner);
                setLink(matchingPartner, matchingPartnerSlot, stock);
            }
        }
        stock.isAttached = hasLink(stock, 1) || hasLink(stock, 2);
    }

    /**
     * Finds the candidate's slot pointing back to this stock, or zero if none
     * can be identified. A UUID or live object wins over numeric-only evidence;
     * two indistinguishable legacy slots cannot select a reciprocal endpoint.
     */
    private static int findReciprocalSlot(AbstractTrains candidate, AbstractTrains stock)
    {
        for (int slot = 1; slot <= 2; slot++)
        {
            if (references(candidate, slot, stock))
            {
                return slot;
            }
        }
        int matchingSlot = 0;
        for (int slot = 1; slot <= 2; slot++)
        {
            double legacyPartnerId = getLegacyPartnerId(candidate, slot);
            if ((getPartnerId(candidate, slot) == null) && (getLoadedPartner(candidate, slot) == null)
                    && hasLegacyId(legacyPartnerId) && (legacyPartnerId == stock.uniqueID))
            {
                if (matchingSlot != 0)
                {
                    return 0;
                }
                matchingSlot = slot;
            }
        }
        return matchingSlot;
    }

    /** Keeps UUID links pending when the partner still holds unmigrated numeric evidence. */
    private static boolean hasLegacyReference(AbstractTrains candidate, AbstractTrains stock)
    {
        for (int slot = 1; slot <= 2; slot++)
        {
            double legacyPartnerId = getLegacyPartnerId(candidate, slot);
            if ((getPartnerId(candidate, slot) == null) && hasLegacyId(legacyPartnerId)
                    && (legacyPartnerId == stock.uniqueID))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Rejects migration if another loaded stock shares this stock's numeric ID
     * and also points at the candidate. This checks ambiguity from both ends,
     * so resolving the other end first cannot silently choose a duplicate.
     */
    private static boolean hasUnambiguousReverseLink(EntityRollingStock candidate, int reciprocalSlot,
            EntityRollingStock stock, List<EntityRollingStock> loadedNeighbors)
    {
        if ((getPartnerId(candidate, reciprocalSlot) != null) || (getLoadedPartner(candidate, reciprocalSlot) != null))
        {
            return true;
        }
        for (EntityRollingStock alternative : loadedNeighbors)
        {
            if ((alternative != stock) && (alternative != candidate) && (alternative.isDead == false)
                    && (alternative.uniqueID == stock.uniqueID) && (findReciprocalSlot(alternative, candidate) != 0))
            {
                return false;
            }
        }
        return true;
    }

    /** Replaces a transient object reference without erasing its saved partner identity. */
    private static void setCachedPartner(AbstractTrains stock, int slot, EntityRollingStock partner)
    {
        if ((getLoadedPartner(stock, slot) != partner) && (stock instanceof EntityRollingStock))
        {
            invalidateConsist((EntityRollingStock) stock);
        }
        if (slot == 1)
        {
            stock.cartLinked1 = partner;
        }
        else
        {
            stock.cartLinked2 = partner;
        }
    }

    /** Removes derived consist membership so unloaded entity instances cannot keep receiving forces. */
    private static void invalidateConsist(EntityRollingStock stock)
    {
        if (stock.trainHandler != null)
        {
            TrainHandler handler = stock.trainHandler;
            EntityRollingStock.allTrains.remove(handler);
            handler.resetTrain();
            stock.trainHandler = null;
        }
    }

    /**
     * Reads saved partner identities and clears transient object references.
     * Numeric-only slots stay available for lazy migration once neighbors load.
     */
    public static void read(AbstractTrains stock, NBTTagCompound tag)
    {
        stock.Link1 = tag.getDouble("Link1");
        stock.Link2 = tag.getDouble("Link2");
        stock.Link1UUID = readPartnerId(tag, "Link1UUID");
        stock.Link2UUID = readPartnerId(tag, "Link2UUID");
        stock.cartLinked1 = null;
        stock.cartLinked2 = null;
        stock.isAttached = hasLink(stock, 1) || hasLink(stock, 2);
    }

    /**
     * Saves UUID partners and preserves unresolved numeric-only references.
     * A live pre-migration partner is captured before saving. Empty slots remove
     * previous UUID tags, allowing callers to reuse an existing compound safely.
     */
    public static void write(AbstractTrains stock, NBTTagCompound tag)
    {
        for (int slot = 1; slot <= 2; slot++)
        {
            EntityRollingStock partner = getLoadedPartner(stock, slot);
            if ((getPartnerId(stock, slot) == null) && (partner != null) && (partner != stock) && hasLink(stock, slot))
            {
                setLink(stock, slot, partner);
            }
            String partnerKey = "Link" + slot + "UUID";
            UUID partnerId = getPartnerId(stock, slot);
            if (partnerId != null)
            {
                tag.setLong(partnerKey + "Most", partnerId.getMostSignificantBits());
                tag.setLong(partnerKey + "Least", partnerId.getLeastSignificantBits());
            }
            else
            {
                tag.removeTag(partnerKey + "Most");
                tag.removeTag(partnerKey + "Least");
            }
            tag.setDouble("Link" + slot, getLegacyPartnerId(stock, slot));
        }
    }

    /** Returns a saved UUID only when both long tags exist; otherwise migration remains pending. */
    private static UUID readPartnerId(NBTTagCompound tag, String partnerKey)
    {
        int longTagType = 4;
        if (tag.hasKey(partnerKey + "Most", longTagType) && tag.hasKey(partnerKey + "Least", longTagType))
        {
            return new UUID(tag.getLong(partnerKey + "Most"), tag.getLong(partnerKey + "Least"));
        }
        return null;
    }
}

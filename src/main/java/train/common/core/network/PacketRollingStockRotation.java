package train.common.core.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import train.common.api.EntityRollingStock;

/**
 * Sent to nearby clients to update the rotation of rolling stock.<p>
 * 
 * Field names adapted from 1.6 Packet code.
 */
public class PacketRollingStockRotation implements IMessage {

	int entityID;
	int rotationYawServer;
	float realRotation;
	int anglePitch;
	int posY;
	boolean isInReverse;

	public PacketRollingStockRotation() {}

	public PacketRollingStockRotation(EntityRollingStock entity, int anglePitch) {

		this.entityID = entity.getEntityId();
		this.rotationYawServer = (int) entity.rotationYaw; // Don't even ASK ME why we do this. Probably an attempt to reduce Packet size, but at what cost of precision..?
		this.realRotation = entity.serverRealRotation;
		this.anglePitch = anglePitch;
		this.posY = Float.floatToIntBits((float) entity.posY); // improved accuracy with no usage increase
		this.isInReverse = entity.isServerInReverse;
	}

	@Override
	public void fromBytes(ByteBuf bbuf) {

		this.entityID = bbuf.readInt();
		this.rotationYawServer = bbuf.readInt();
		this.realRotation = bbuf.readInt();
		this.anglePitch = bbuf.readInt();
		this.posY = bbuf.readInt();
		this.isInReverse = bbuf.readBoolean();
		if (bbuf.readableBytes() == 1) {
			this.realRotation += bbuf.readByte() / 128.0F;
		}
	}

	@Override
	public void toBytes(ByteBuf bbuf) {

		bbuf.writeInt(this.entityID);
		bbuf.writeInt(this.rotationYawServer);
		bbuf.writeInt((int) this.realRotation);
		bbuf.writeInt(this.anglePitch);
		bbuf.writeInt(this.posY);
		bbuf.writeBoolean(this.isInReverse);
		// Preserve the legacy prefix and send sub-degree body yaw in one signed byte.
		bbuf.writeByte((int) ((realRotation % 1.0F) * 128));
	}

	public static class Handler implements IMessageHandler<PacketRollingStockRotation, IMessage> {

		@Override
		public IMessage onMessage(PacketRollingStockRotation message, MessageContext context)
		{
			Minecraft mc = Minecraft.getMinecraft();
			mc.func_152344_a(() ->
			{
				if (mc.theWorld == null)
				{
					return;
				}
				Entity entity = mc.theWorld.getEntityByID(message.entityID);
				if ((entity instanceof EntityRollingStock) == false)
				{
					return;
				}
				EntityRollingStock rollingStock = (EntityRollingStock) entity;
				rollingStock.rotationYawClient = message.rotationYawServer;
				rollingStock.rotationYawClientReal = message.realRotation;
				rollingStock.anglePitchClient = message.anglePitch;
				rollingStock.isClientInReverse = message.isInReverse;
				rollingStock.setYFromServer(Float.intBitsToFloat(message.posY));
			});
			return null;
		}
	}
}

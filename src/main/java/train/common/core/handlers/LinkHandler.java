package train.common.core.handlers;

import mods.railcraft.api.tracks.RailTools;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import train.common.api.AbstractTrains;
import train.common.api.EntityRollingStock;
import train.common.api.RollingStockCouplings;

import java.util.List;

public class LinkHandler {

	private World worldObj;

	public LinkHandler(World world) {
		worldObj = world;
	}

	/* coupling cart stuff */
	public void handleStake(EntityRollingStock entityOne, AxisAlignedBB customBoundingBox) {


		if (entityOne.isAttaching) {
			List lis = worldObj.getEntitiesWithinAABBExcludingEntity(entityOne, customBoundingBox.expand(15, 5, 15));
			if (entityOne.bogieLoco != null) {
				lis.addAll(worldObj.getEntitiesWithinAABBExcludingEntity(entityOne, entityOne.bogieLoco.boundingBox.expand(7, 5, 7)));
			}


			if (lis != null && lis.size() > 0) {
				for (Object ent : lis) {

					/**
					 * first testing if the link can be emptied
					 */
					//if (entityOne instanceof AbstractTrains && entity instanceof AbstractTrains && ((EntityRollingStock)entityOne).updateTicks%10==0) {
					//doesLink1StillExist(entityOne, lis);
					//doesLink2StillExist(entityOne, lis);
					//}

					if (ent instanceof EntityRollingStock && ((EntityRollingStock) ent).isAttaching) {
						addStake((EntityRollingStock) ent, entityOne, true);
					}

				}

			}
		}

			if ( entityOne.cartLinked1 != null) {
				StakePhysic(entityOne.cartLinked1, entityOne, 1);
			}
			if (entityOne.cartLinked2 != null) {
				StakePhysic(entityOne.cartLinked2, entityOne, 2);
			}
	}

	/**
	 * testing if the attached cart on link1 still exist
	 * 
	 * @param entityOne
	 * @param lis
	 */
	private void doesLink1StillExist(Entity entityOne, List lis) {
		boolean link1Missing = false;
		boolean link2Missing = false;
		
		for (int j1 = 0; j1 < lis.size(); j1++) {
			Entity entity = (Entity) lis.get(j1);
			/**
			 * Check if the entity with the registered ID still exist
			 */
			if (entity instanceof AbstractTrains && (((AbstractTrains) entity).getUniqueTrainID() == ((AbstractTrains) entityOne).Link1)) {
				link1Missing = false;
			}
			else{
				link1Missing = true;
			}
			if (entity instanceof AbstractTrains && (((AbstractTrains) entity).getUniqueTrainID() == ((AbstractTrains) entityOne).Link2)) {
				link2Missing = false;
			}else{
				link2Missing = true;
			}

		}
		((AbstractTrains)entityOne).clearLinkTimer++;
		if(((AbstractTrains)entityOne).clearLinkTimer<20)return;
		((AbstractTrains)entityOne).clearLinkTimer=0;
		//System.out.println("link1Missing "+link1Missing+" link2Missing "+link2Missing);
		
		if(link1Missing && ((AbstractTrains) entityOne).Link1!=0 && ((AbstractTrains) entityOne).Link1!=-1){
			System.out.println("clear 1   "+((AbstractTrains) entityOne).Link1+"  "+entityOne);
			freeLink1(entityOne);
		}
		if(link2Missing && ((AbstractTrains) entityOne).Link2!=0 && ((AbstractTrains) entityOne).Link2!=-1){
			System.out.println("clear 2   "+((AbstractTrains) entityOne).Link2+"  "+entityOne);
			freeLink2(entityOne);
		}
		/*if (((AbstractTrains) entityOne).Link1 != 0)
			freeLink1(entityOne);
		/**
		 * When links are reseted with Draft gear, it's set to -1 so freeLink() is called
		 */
		/*if (((AbstractTrains) entityOne).Link1 == -1)
			freeLink1(entityOne);*/

	}

	/**
	 * testing if the attached cart on link2 still exist
	 * 
	 * @param entityOne
	 * @param lis
	 */
	private void doesLink2StillExist(Entity entityOne, List lis) {
		for (int j1 = 0; j1 < lis.size(); j1++) {
			Entity entity = (Entity) lis.get(j1);
			/**
			 * Check if the entity with the registered ID still exist
			 */
			if (entity instanceof AbstractTrains && (((AbstractTrains) entity).getUniqueTrainID() == ((AbstractTrains) entityOne).Link2)) {

				return;
			}
		}
		((AbstractTrains)entityOne).clearLinkTimer++;
		if(((AbstractTrains)entityOne).clearLinkTimer<60)return;
		((AbstractTrains)entityOne).clearLinkTimer=0;
		System.out.println("clear 1   "+((AbstractTrains) entityOne).Link1+"  "+entityOne);
		//System.out.println("clear 2"+entityOne);
		
		if (((AbstractTrains) entityOne).Link2 != 0)
			freeLink2(entityOne);
		/**
		 * When links are reseted with Draft gear, it's set to -1 so freeLink() is called
		 */
		if (((AbstractTrains) entityOne).Link2 == -1)
			freeLink2(entityOne);
	}

	/**
	 * obvious
	 * 
	 * @param entity
	 */
	private void freeLink1(Entity entity) {
		if (entity instanceof EntityRollingStock) {
			((AbstractTrains) entity).Link1 = 0;
			((AbstractTrains) entity).cartLinked1 = null;
			((EntityRollingStock) entity).RollingStock.clear();
			// System.out.println("free link1 "+entity);
		}

	}

	/**
	 * same
	 * 
	 * @param entity
	 */
	private void freeLink2(Entity entity) {
		if (entity instanceof EntityRollingStock) {
			((AbstractTrains) entity).Link2 = 0;
			((AbstractTrains) entity).cartLinked2 = null;
			((EntityRollingStock) entity).RollingStock.clear();
			// System.out.println("free link2 "+entity);
		}
	}

	/**
	 * First it resets linkageNumber then it checks the links if link1 exist then linkageNumber++ else linkageNumber-- (only if linkageNumber is higher than 0) Same for link2
	 * 
	 * @param entity
	 */
	private void addLinkNumber(Entity entity) {
		((EntityRollingStock) entity).linkageNumber = 0;

		if (((AbstractTrains) entity).Link1 != 0) {
			((EntityRollingStock) entity).linkageNumber++;
		}
		else if (((EntityRollingStock) entity).linkageNumber > 0) {
			((EntityRollingStock) entity).linkageNumber--;
		}
		if (((AbstractTrains) entity).Link2 != 0) {
			((EntityRollingStock) entity).linkageNumber++;
		}
		else if (((EntityRollingStock) entity).linkageNumber > 0) {
			((EntityRollingStock) entity).linkageNumber--;
		}

	}


	private float distanceBehindCart;
	/**
	 * Attaching to colliding carts
	 */
	public void addStake(EntityRollingStock cart1, EntityRollingStock cart2, boolean byPlayer)
	{
		if (worldObj.isRemote || (cart1 == cart2) || cart1.isDead || cart2.isDead
				|| areLinked(cart1, cart2))
		{
			return;
		}
		int firstStockSlot = 0;
		if (RollingStockCouplings.hasLink(cart1, 1) == false)
		{
			firstStockSlot = 1;
		}
		else if (RollingStockCouplings.hasLink(cart1, 2) == false)
		{
			firstStockSlot = 2;
		}
		int secondStockSlot = 0;
		if (RollingStockCouplings.hasLink(cart2, 1) == false)
		{
			secondStockSlot = 1;
		}
		else if (RollingStockCouplings.hasLink(cart2, 2) == false)
		{
			secondStockSlot = 2;
		}
		if ((firstStockSlot == 0) || (secondStockSlot == 0))
		{
			return;
		}
			distanceBehindCart = cart1.getLinkageDistance((EntityMinecart) cart1);
			if (cart2.isAttaching && cart1.isAttaching) {

				double distancesX[] = new double[4];
				double distancesZ[] = new double[4];
				double euclidian[] = new double[4];

				double d=0;
				double d1=0;

				if(cart1.bogieLoco!=null || cart2.bogieLoco!=null){

					if(cart1.bogieLoco!=null && cart2.bogieLoco==null){
						distancesX[0] = cart1.posX - cart2.posX ;
						distancesZ[0] = cart1.posZ - cart2.posZ ;

						distancesX[1] = cart1.bogieLoco.posX - cart2.posX ;
						distancesZ[1] = cart1.bogieLoco.posZ - cart2.posZ ;

						distancesX[2] = 100;
						distancesZ[2] = 100;
						distancesX[3] = 100;
						distancesZ[3] = 100;
						for(int i = 0; i< distancesX.length;i++){
							euclidian[i] = MathHelper.sqrt_double((distancesX[i] * distancesX[i]) + (distancesZ[i] * distancesZ[i]));
						}

					}else if(cart1.bogieLoco==null){
						distancesX[0] = cart1.posX - cart2.posX ;
						distancesZ[0] = cart1.posZ - cart2.posZ ;
						distancesX[1] = cart1.posX - cart2.bogieLoco.posX ;
						distancesZ[1] = cart1.posZ - cart2.bogieLoco.posZ ;

						distancesX[2] = 100;
						distancesZ[2] = 100;
						distancesX[3] = 100;
						distancesZ[3] = 100;
						for(int i = 0; i< distancesX.length;i++){
							euclidian[i] = MathHelper.sqrt_double((distancesX[i] * distancesX[i]) + (distancesZ[i] * distancesZ[i]));
						}

					}else{
						distancesX[0] = cart1.posX - cart2.posX ;
						distancesZ[0] = cart1.posZ - cart2.posZ ;
						distancesX[1] = cart1.bogieLoco.posX - cart2.posX ;
						distancesZ[1] = cart1.bogieLoco.posZ - cart2.posZ ;
						distancesX[2] = cart1.posX - cart2.bogieLoco.posX ;
						distancesZ[2] = cart1.posZ - cart2.bogieLoco.posZ ;
						distancesX[3] = cart1.bogieLoco.posX - cart2.bogieLoco.posX ;
						distancesZ[3] = cart1.bogieLoco.posZ - cart2.bogieLoco.posZ ;

						for(int i = 0; i< distancesX.length;i++){
							euclidian[i] = MathHelper.sqrt_double((distancesX[i] * distancesX[i]) + (distancesZ[i] * distancesZ[i]));
						}
					}
					double minX = euclidian[0];
					int minIndex=0;
					for ( int k=0; k<euclidian.length; k++ )
					{
						if ( Math.abs(euclidian[k]) < Math.abs(minX)){
							minX = euclidian[k];
							minIndex = k;
						}
					}

					d = distancesX[minIndex];
					d1 = distancesZ[minIndex];

				}else{
					d = cart1.posX - cart2.posX;
					d1 = cart1.posZ - cart2.posZ;
				}
				//System.out.println(d2);
				if (MathHelper.sqrt_double((d * d) + (d1 * d1)) <= distanceBehindCart) {
					RollingStockCouplings.setLink(cart1, firstStockSlot, cart2);
					RollingStockCouplings.setLink(cart2, secondStockSlot, cart1);

					if(!cart1.RollingStock.contains(cart2)){
						cart1.RollingStock.add(cart2);
					}

					if(!cart2.RollingStock.contains(cart1)){
						cart2.RollingStock.add(cart1);
					}

					cart2.isAttached = true;

					cart2.isAttaching = false;

					cart1.isAttaching = false;


					cart1.isAttached = true;

					if ((cart2.cartLinked1 != null) && (cart2.cartLinked1.trainHandler != null))
					{
						EntityRollingStock.allTrains.remove(cart2.cartLinked1.trainHandler);
						cart2.cartLinked1.trainHandler.getTrains().clear();
						//System.out.println("clearing linked 1");
					}
					if (cart2.cartLinked2 != null && cart2.cartLinked2.trainHandler != null) {
						EntityRollingStock.allTrains.remove(cart2.cartLinked2.trainHandler);
						cart2.cartLinked2.trainHandler.getTrains().clear();
						//System.out.println("clearing linked 2");
					}


					// Send coupled message to every player within 20 blocks.
					List entityList = cart1.worldObj.getEntitiesWithinAABBExcludingEntity(cart1, cart1.boundingBox.expand(10, 10, 10));
					for (Object entity : entityList) {
						if (entity instanceof EntityPlayer) {
							((EntityPlayer) entity).addChatMessage(new ChatComponentText("Attached " + StatCollector.translateToLocal(cart1.getTrainName()) + " to " + StatCollector.translateToLocal(cart2.getTrainName()) + "!"));
						}
					}
				}
			}
	}

	/** Returns whether either stock identifies the other as a coupling partner. */
	public boolean areLinked(Entity cart1, Entity cart2)
	{
		if (((cart1 instanceof AbstractTrains) == false) || ((cart2 instanceof AbstractTrains) == false))
		{
			return false;
		}
		return (cart1 != cart2) && (RollingStockCouplings.references((AbstractTrains) cart1, (AbstractTrains) cart2)
				|| RollingStockCouplings.references((AbstractTrains) cart2, (AbstractTrains) cart1));
	}

	/**
	 * getting the optimal distance for each cart
	 * 
	 * @param cart1
	 * @param cart2
	 * @return
	 */
	public float getOptimalDistance(AbstractTrains cart1, AbstractTrains cart2) {
		return cart1.getOptimalDistance(cart2)+cart2.getOptimalDistance(cart1);
	}

	/**
	 * testing if the cart can pull or not
	 * 
	 * @param cart1
	 * @param cart2
	 * @return
	 */
	private boolean canCartBeAdjustedBy(Entity cart1, Entity cart2) {
		if (cart1 == cart2) {
			return false;
		}
		// System.out.println("cart "+cart1+"  cart adjusted "+((EntityRollingStock)cart1).canBeAdjusted((EntityMinecart)cart2));
		if (((cart1 instanceof EntityRollingStock)) && (!((EntityRollingStock) cart1).canBeAdjusted((EntityMinecart) cart2))) {
			return false;
		}
		return !RailTools.isCartLockedDown((EntityMinecart) cart1);
	}

	/**
	 * Handles the cart coupling physics
	 */
	private void StakePhysic(EntityRollingStock cart1, EntityRollingStock cart2, int linkIndex) {
		if (worldObj.isRemote || cart1.updateTicks<5 || cart2.updateTicks<5) {
			return;
		}
		if (cart2.isAttached && cart1.isAttached && areLinked(cart2, cart1)) {


			boolean adj1 = canCartBeAdjustedBy(cart1, cart2);
			boolean adj2 = canCartBeAdjustedBy(cart2, cart1);


			double distancesX[] = new double[4];
			double distancesZ[] = new double[4];
			double euclidian[] = new double[4];

			double d=0;
			double d1=0;
			double vecX=0;
			double vecZ=0;
			int minIndex=0;

			if(cart1.bogieLoco!=null || cart2.bogieLoco!=null){

				if(cart1.bogieLoco!=null && cart2.bogieLoco==null){
					distancesX[0] = cart1.posX - cart2.posX ;
					distancesZ[0] = cart1.posZ - cart2.posZ ;

					distancesX[1] = cart1.bogieLoco.posX - cart2.posX ;
					distancesZ[1] = cart1.bogieLoco.posZ - cart2.posZ ;

					distancesX[2] = 100;
					distancesZ[2] = 100;
					distancesX[3] = 100;
					distancesZ[3] = 100;
					for(int i = 0; i< distancesX.length;i++){
						euclidian[i] = MathHelper.sqrt_double((distancesX[i] * distancesX[i]) + (distancesZ[i] * distancesZ[i]));
					}

				}else if(cart1.bogieLoco==null){
					distancesX[0] = cart1.posX - cart2.posX ;
					distancesZ[0] = cart1.posZ - cart2.posZ ;
					distancesX[1] = cart1.posX - cart2.bogieLoco.posX ;
					distancesZ[1] = cart1.posZ - cart2.bogieLoco.posZ ;

					distancesX[2] = 100;
					distancesZ[2] = 100;
					distancesX[3] = 100;
					distancesZ[3] = 100;
					for(int i = 0; i< distancesX.length;i++){
						euclidian[i] = MathHelper.sqrt_double((distancesX[i] * distancesX[i]) + (distancesZ[i] * distancesZ[i]));
					}

				}else{
					distancesX[0] = cart1.posX - cart2.posX ;
					distancesZ[0] = cart1.posZ - cart2.posZ ;
					distancesX[1] = cart1.bogieLoco.posX - cart2.posX ;
					distancesZ[1] = cart1.bogieLoco.posZ - cart2.posZ ;
					distancesX[2] = cart1.posX - cart2.bogieLoco.posX ;
					distancesZ[2] = cart1.posZ - cart2.bogieLoco.posZ ;
					distancesX[3] = cart1.bogieLoco.posX - cart2.bogieLoco.posX ;
					distancesZ[3] = cart1.bogieLoco.posZ - cart2.bogieLoco.posZ ;

					for(int i = 0; i< distancesX.length;i++){
						euclidian[i] = MathHelper.sqrt_double((distancesX[i] * distancesX[i]) + (distancesZ[i] * distancesZ[i]));
					}
				}
				double minX = euclidian[0];
				for ( int k=0; k<euclidian.length; k++ )
				{
					if ( Math.abs(euclidian[k]) < Math.abs(minX)){
						minX = euclidian[k];
						minIndex = k;
					}
				}

				d = distancesX[minIndex];
				d1 = distancesZ[minIndex];
				vecX=d;
				vecZ=d1;

			}else{
				d = cart1.posX - cart2.posX;
				d1 = cart1.posZ - cart2.posZ;
				vecX = cart1.posX - cart2.posX;
				vecZ = cart1.posZ - cart2.posZ;
			}

			double d2 = MathHelper.sqrt_double((d * d) + (d1 * d1));
			if(d2>20){
				//System.out.println("distance too big "+ cart1 +" "+cart2);
				if(cart1.worldObj!=null){
					EntityPlayer player = cart1.worldObj.getClosestPlayer(cart1.posX, cart1.posY, cart1.posZ, 300);
					if(player!=null){
						player.addChatMessage(new ChatComponentText(String.format("[TRAINCRAFT] The rolling stock at %d %d %d had a problem loading and has lost its link. Attached cart was too far away", (int)cart1.posX, (int)cart1.posY, (int)cart1.posZ)));
					}
				}
				
				RollingStockCouplings.disconnect(cart1, cart2);
				return;
			}
			double vecNorm = MathHelper.sqrt_double(vecX * vecX + vecZ * vecZ);
			// Coincident coupling points have no direction. Normalizing them would
			// inject NaN into both cars and then into the rest of the consist.
			double minimumCouplingVectorLength = 0.0000001D;
			if ((Double.isFinite(vecNorm) == false) || (vecNorm < minimumCouplingVectorLength))
			{
				return;
			}

			double unitX = vecX / vecNorm;
			double unitZ = vecZ / vecNorm;

			double stretch = d2 -getOptimalDistance(cart1, cart2);
			//System.out.println("stretch "+stretch);

			//spring seems to be the strength behind keeping stuff together
			double springX = limitForce(0.4D * stretch * vecX * -1);//0.4 is default, 0.1 lets you couple nose to nose, 0.25 starts accordianing
			double springZ = limitForce(0.4D * stretch * vecZ * -1);//the lower the number, the less strength the coupling has
			//System.out.println("SPRING_X "+springX);
			//System.out.println("SPRING_Z "+springZ);


			if (adj1) {
				cart1.motionX += springX;
				cart1.motionZ += springZ;
			}
			if (adj2) {
				cart2.motionX -= springX;
				cart2.motionZ -= springZ;
			}

			double dot = (cart1.motionX - cart2.motionX) * unitX + (cart1.motionZ - cart2.motionZ) * unitZ;

			//damp seems to be the "smoothness" of the link / reduces movement. higher the number, the less resistance
			double dampX = limitForce(0.4D * dot * unitX * -1);// 0.4
			double dampZ = limitForce(0.4D * dot * unitZ * -1);//higher numbers tend to slowly merge things together, lower causes rapid merge, default doesnt break?
			//System.out.println("DAMP_X "+dampX);
			/*if (cart1.motionZ > 1D || cart2.motionZ > 1D){
				System.out.println("DAMP_Z "+dampZ);
				System.out.println("SPRING_Z "+springZ);
			}*/

			if (adj1) {
				cart1.motionX += dampX;
				cart1.motionZ += dampZ;
			}
			if (adj2) {
				cart2.motionX -= dampX;
				cart2.motionZ -= dampZ;
			}
		}
	}

	private double limitForce(double force) {
		return Math.copySign(Math.abs(Math.min(Math.abs(force), 14.0D)), force);//14.0D default
	}
	private double limitForce(double force, double max) {
		return Math.copySign(Math.abs(Math.min(Math.abs(force), max)),  force);
	}
}
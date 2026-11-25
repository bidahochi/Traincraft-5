package train.client.render;

import train.client.render.lighting.ClientRollingStockLighting;
import train.client.render.lighting.LightEffectRenderBatch;
import train.client.render.lighting.RollingStockDepthMask;
import train.client.render.lighting.RollingStockLightOcclusion;
import train.client.render.translucency.TmtTranslucencyContext;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.block.BlockRailBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;
import tmt.ModelBase;
import tmt.ModelRendererTurboBatch;
import tmt.Tessellator;
import train.client.render.register.SubTrainRenderRecord;
import train.common.api.AbstractRotarySnowPlow;
import train.common.api.EntityRollingStock;
import train.common.api.Locomotive;
import train.common.entity.rollingStock.EntityTracksBuilder;
import train.client.render.register.ITrainRenderRecord;
import train.common.overlaytexture.OverlayTextureManager;
import train.common.utils.devutils.DebugUtil;

import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.TimeUnit;

@SideOnly(Side.CLIENT)
public class RenderRollingStock extends Render {
	/* Smoke and explosion position arrays use [0] = local x, [1] = local y, [2] = local z. */
	private static Random random = new Random();

	public RenderRollingStock() {
		this.shadowSize = 0.5F;
	}

	/**Bigger = smoother but laggier.*/
	private static final float PITCH_LAG_BLOCKS = 1.0F;
	/** Clamp for the time constant in seconds. MIN limits how steppy it can look at speed. */
	private static final float PITCH_TAU_MIN = 0.04F;
	private static final float PITCH_TAU_MAX = 0.12F;

	/**
	 * Renders the Minecart.
	 */

	public final void renderTheMinecart(EntityRollingStock cart, double x, double y, double z, float yaw, float time, boolean renderModeGUI)
	{
        if (renderModeGUI == false)
        {
            // Demand discovery must run before the model is drawn, but most stock can avoid all
            // occlusion capture when no projected fixture is active anywhere near it.
            if (cart.modelInstance == null)
            {
                // Fixture metadata is model-instance keyed, so resolve the shared model before the
                // scene-wide scan on a vehicle's first visible frame.
                cart.modelInstance = cart.getRenderSpec().getModel();
            }
            LightEffectRenderBatch.prepareRollingStockOcclusion(
                cart.worldObj, ClientRollingStockLighting.animationTime(cart.worldObj.getTotalWorldTime(), time));
            if (LightEffectRenderBatch.rollingStockOcclusionRequired())
            {
                LightEffectRenderBatch.captureWorldView();
            }
        }
		GL11.glPushMatrix();
		long var10 = cart.getEntityId() * 493286711L;
		var10 = var10 * var10 * 4392167121L + var10 * 98761L;
		float var12 = (((var10 >> 16 & 7L) + 0.5F) / 8.0F - 0.5F) * 0.004F;
		float var13 = (((var10 >> 20 & 7L) + 0.5F) / 8.0F - 0.5F) * 0.004F;
		float var14 = (((var10 >> 24 & 7L) + 0.5F) / 8.0F - 0.5F) * 0.004F;
		GL11.glTranslatef(var12, var13, var14);
		double var15 = cart.lastTickPosX + (cart.posX - cart.lastTickPosX) * time;
		double var17 = cart.lastTickPosY + (cart.posY - cart.lastTickPosY) * time;
		double var19 = cart.lastTickPosZ + (cart.posZ - cart.lastTickPosZ) * time;
		Vec3 var23 = cart.func_70489_a(var15, var17, var19);
		float bodyYaw = renderModeGUI ? cart.rotationYawClientReal : cart.getClientBodyYaw(time);
		float bodyPitch = renderModeGUI ? (float) cart.anglePitchClient : cart.getClientBodyPitch(time);
		float pitch = cart.prevRotationPitch + (cart.rotationPitch - cart.prevRotationPitch) * time;
		Vec3 renderYVect = cart.yVector(var15, var17, var19);//only on TC rails
		boolean onTCRail = renderYVect != null;
		if (!renderModeGUI)
		{
			long nowMs = Minecraft.getSystemTime();
			if (onTCRail)
			{
				cart.lastTCRailMs = nowMs;
			}
			else if (var23 == null && cart.lastTCRailMs != 0L && nowMs - cart.lastTCRailMs < 300L)
			{
				onTCRail = true; // brief lookup miss: keep the TC pitch path
			}
		}
		if (var23 != null) {
			Vec3 var25 = cart.func_70495_a(var15, var17, var19, 0.30000001192092896D);
			Vec3 var26 = cart.func_70495_a(var15, var17, var19, -0.30000001192092896D);

			if (var25 == null) {
				var25 = var23;
			}

			if (var26 == null) {
				var26 = var23;
			}

			x += var23.xCoord - var15;
			y += (var25.yCoord + var26.yCoord) / 2.0D - var17;
			z += var23.zCoord - var19;
			Vec3 var27 = var26.addVector(-var25.xCoord, -var25.yCoord, -var25.zCoord);

			if (var27.lengthVector() != 0.0D) {
				var27 = var27.normalize();
				yaw = (float) (Math.atan2(var27.zCoord, var27.xCoord) / Math.PI) * 180F;
				pitch = (float) (Math.atan(var27.yCoord) * 73.0D);
			}

		}else
        { if (renderYVect != null)//only on TC rails
            {
			Vec3 var25 = cart.renderY(var15, var17, var19, 0.30000001192092896D);
			Vec3 var26 = cart.renderY(var15, var17, var19, -0.30000001192092896D);

			if (var25 == null) {
				var25 = renderYVect;
			}

			if (var26 == null) {
				var26 = renderYVect;
			}
			y += (var25.yCoord + var26.yCoord) / 2.0D - var17;
		}
        }

		yaw %= 360.0F;
		if (yaw < 0.0F) {
			yaw += 360.0F;
		}
		yaw += 360.0F;

		float serverYaw = (cart.rotationYaw + 180) % 360;
		if (serverYaw < 0.0F) {
			serverYaw += 360.0F;
		}
		serverYaw += 360.0F;
		if (Math.abs(MathHelper.wrapAngleTo180_float(yaw - serverYaw)) > 90.0F)
		{
			yaw += 180.0F;
			pitch = -pitch;
		}
		/*if (var23 == null && Math.abs(yaw - serverYaw) < 90.0D) {
			pitch = -pitch;
		}*/
		//System.out.println(Math.abs(yaw - serverYaw));
		//System.out.println("yaw after "+yaw+" server yaw after "+serverYaw);

		GL11.glTranslatef((float) x, (float) y, (float) z);
		int i = MathHelper.floor_double(cart.posX);
		int j = MathHelper.floor_double(cart.posY);
		int k = MathHelper.floor_double(cart.posZ);

		// NOTE: func_150049_b_ = isRailBlockAt
		if (cart.worldObj != null && (BlockRailBase.func_150049_b_(cart.worldObj, i, j, k)
				|| BlockRailBase.func_150049_b_(cart.worldObj, i, j - 1, k))) {
			cart.setMountedYOffset(-0.55);
		} else
        { if (cart.posYFromServer != 0) {
			cart.setMountedYOffset(-0.5);
			GL11.glTranslatef(0f, -0.30f, 0f);
		}
        }
		if (cart.bogieLoco != null)// || cart.bogieUtility[0]!=null){
        {
			GL11.glRotatef(90.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
			cart.setRenderYaw(bodyYaw);
			cart.setRenderPitch(pitch);
		}
		else
		{
			// NOTE: func_150049_b_ = isRailBlockAt
			if (cart.worldObj!=null && (BlockRailBase.func_150049_b_(cart.worldObj, i, j, k) || BlockRailBase.func_150049_b_(cart.worldObj, i, j-1, k) ))
			{
				GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
				cart.setRenderYaw(yaw);
				cart.setRenderPitch(pitch);
			}
			else
			{
				GL11.glRotatef(-bodyYaw, 0.0F, 1.0F, 0.0F);
				cart.setRenderYaw(bodyYaw);
				cart.setRenderPitch(pitch);
			}
		}

		//if(cart.bogie!=null)cart.worldObj.spawnParticle("reddust", cart.bogie.posX, cart.bogie.posY, cart.bogie.posZ, 0.1, 0.4, 0.1);

		//GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
		if (cart.bogieLoco != null) {
			float targetPitch = (float) (cart.anglePitchClient / 60.0D * (180.0D / Math.PI)); // value is radians * 60
			float drawPitch = renderModeGUI ? targetPitch : smoothPitch(cart, targetPitch);
			GL11.glRotatef(-drawPitch, 0.0F, 0.0F, 1.0F);
		}
		else
		{
			if(onTCRail)
			{
				pitch = (float)cart.anglePitchClient/60;


				float rawSign = 1.0F;
				if(cart.rotationYawClientReal>-5 && cart.rotationYawClientReal<5) rawSign = -rawSign;
				if(!cart.isClientInReverse && (cart.rotationYawClientReal>85 && cart.rotationYawClientReal<95)) rawSign = -rawSign;
				if(cart.isClientInReverse && (cart.rotationYawClientReal<-265 && cart.rotationYawClientReal>-275)) rawSign = -rawSign;

				double mdx = cart.posX - cart.lastTickPosX;
				double mdz = cart.posZ - cart.lastTickPosZ;
				boolean moving = mdx * mdx + mdz * mdz > 0.0004D;

				pitch *= renderModeGUI ? rawSign : latchPitchSign(cart, rawSign, moving);
				if (cart.dbgBranch == 2) System.out.println("[PITCH BRANCH] fallback -> TC id=" + cart.getEntityId());
				cart.dbgBranch = 1;
				if (!renderModeGUI && Math.abs(pitch - cart.dbgLastPitch) > 2.0F)
					System.out.println("[PITCH JUMP] id=" + cart.getEntityId() + " target=" + pitch + " last=" + cart.dbgLastPitch
							+ " raw=" + (cart.anglePitchClient / 60.0) + " yawReal=" + cart.rotationYawClientReal
							+ " reverse=" + cart.isClientInReverse);
				cart.dbgLastPitch = pitch;
				if (!renderModeGUI) pitch = smoothPitch(cart, pitch);
				GL11.glRotatef(pitch, 0.0F, 0.0F, 1.0F);
			}
			else{
				if (cart.bogieLoco == null)
				{
					if (cart.dbgBranch == 1) System.out.println("[PITCH BRANCH] TC -> fallback id=" + cart.getEntityId() + " rotationPitch=" + cart.rotationPitch);
					cart.dbgBranch = 2;
				}
				GL11.glRotatef(-pitch, 0.0F, 0.0F, 1.0F);
			}
		}
		float var28 = cart.getRollingAmplitude() - time;
		float var30 = cart.getDamage() - time;

		if (var30 < 0.0F) {
			var30 = 0.0F;
		}

		if (var28 > 0.0F) {
			float angle = MathHelper.sin(var28) * var28 * var30 / 10.0F;
			angle = Math.min(angle, 0.8F);
			angle = Math.copySign(angle, cart.getRollingDirection());
			GL11.glRotatef(angle, 1.0F, 0.0F, 0.0F);
		}

		if (cart.modelOffsets() != null)
		{
			GL11.glTranslatef(cart.modelOffsets()[0], cart.modelOffsets()[1], cart.modelOffsets()[2]);
		}

		if (cart.modelRotations() != null)
		{
			GL11.glRotatef(cart.modelRotations()[0], 1.0F, 0.0F, 0.0F);
			GL11.glRotatef(cart.modelRotations()[1], 0.0F, 1.0F, 0.0F);
			GL11.glRotatef(cart.modelRotations()[2], 0.0F, 0.0F, 1.0F);
		}


		if (cart.getRenderScale() != null)
		{
			GL11.glScalef(cart.getRenderScale()[0], cart.getRenderScale()[1], cart.getRenderScale()[2]);
		}

        ResourceLocation lightingTexture;

		if (cart.acceptsOverlayTextures() == false ||cart.getOverlayTextureContainer().hasActiveOverlays() == false)
		{
            lightingTexture =getTexture(cart);
            Tessellator.bindTexture(lightingTexture);
		}
		else
		{
			if (cart.getOverlayTextureContainer().markedForUpdate)
            {
				cart.getOverlayTextureContainer().renderTexture();
            }
            lightingTexture =cart.getOverlayTextureContainer().getOverlaidTextureResource();
            if (lightingTexture == null)
            {
                lightingTexture = getTexture(cart);
            }
            Tessellator.bindTexture(lightingTexture);
		}
		int skyLight = cart.worldObj.getLightBrightnessForSkyBlocks(i, j, k, 0);
		if (!renderModeGUI)
		{
			GL11.glEnable(GL11.GL_LIGHTING);
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, skyLight % 65536,
					skyLight / 65536f);
		}
		else
		{
			if (renderGUIFullBright)
            {
				GL11.glDisable(GL11.GL_LIGHTING);
            }
			OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240f,
					240f);
		}

		if (cart.modelInstance == null)
		{
			cart.modelInstance = cart.getRenderSpec().getModel();
		}
        boolean captureBeamOcclusion =
            renderModeGUI == false
            && LightEffectRenderBatch.rollingStockOcclusionRequired(cart);
        // World effects are deferred until RenderWorldLast, matching the
        // AFTER_BLOCK_ENTITIES pass. GUI renders must not enter that world queue.
        if (renderModeGUI == false)
        {
            if (captureBeamOcclusion)
            {
                RollingStockLightOcclusion.beginStock(cart);
                RollingStockDepthMask.beginModel(cart.getEntityId());
            }
            ClientRollingStockLighting.begin(cart, time, lightingTexture);
        }

		// end() is intentionally paired even for GUI rendering, matching the previous cleanup path;
		// it is a harmless no-op when no enhanced-lighting context was opened.
		boolean lightingActive = true;
		boolean occlusionActive = captureBeamOcclusion;
		boolean mayContainTranslucency;
		try
		{
			TmtTranslucencyContext.beginTextureInspection(lightingTexture);
			try
			{
				GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_ENABLE_BIT);
				try
				{
					GL11.glDisable(GL11.GL_BLEND);
					GL11.glEnable(GL11.GL_ALPHA_TEST);
					GL11.glAlphaFunc(GL11.GL_GEQUAL, 1.0F);
					GL11.glDepthMask(true);
					renderModelGeometry(cart);
				}
				finally
				{
					GL11.glPopAttrib();
				}
			}
			finally
			{
				mayContainTranslucency = TmtTranslucencyContext.endTextureInspection();
			}

			// Finish solid-only lighting and beam/depth capture before translucent pixels. Glass
			// must not become a solid beam blocker, shadow mask, or duplicate light source.
			if (lightingActive)
			{
				ClientRollingStockLighting.end();
				lightingActive = false;
			}
			if (occlusionActive)
			{
				RollingStockDepthMask.endModel();
				RollingStockLightOcclusion.endStock();
				occlusionActive = false;
			}

			if (mayContainTranslucency)
			{
				if (renderModeGUI == false)
				{
					RollingStockTranslucencyQueue.submit(cart, lightingTexture, skyLight);
				}
				else
				{
					// GUI previews have no world-last phase, so replay their translucent pixels now.
					Tessellator.bindTexture(lightingTexture);
					GL11.glPushAttrib(
						GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_ENABLE_BIT);
					try
					{
						TmtTranslucencyContext.beginReplay();
						GL11.glEnable(GL11.GL_BLEND);
						GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
						GL11.glEnable(GL11.GL_ALPHA_TEST);
						GL11.glAlphaFunc(GL11.GL_LESS, 1.0F);
						GL11.glDepthMask(false);
						renderModelGeometry(cart);
					}
					finally
					{
						TmtTranslucencyContext.endReplay();
						GL11.glPopAttrib();
					}
				}
			}
		}
		finally
		{
			if (lightingActive)
			{
				ClientRollingStockLighting.end();
			}
			if (occlusionActive)
			{
				RollingStockDepthMask.endModel();
				RollingStockLightOcclusion.endStock();
			}
		}

		if (cart.hasSmoke())
		{
			SubTrainRenderRecord subTrainRender = cart.getSubTrainRenderRecordSpec();
			ArrayList<double[]> smokePosition = subTrainRender.getSmokeFX();

			if (cart.bogieLoco != null)// || cart.bogieUtility[0]!=null){
            {
				renderSmokeFX(cart, 90 + cart.rotationYawClientReal, (float) cart.anglePitchClient, subTrainRender.getSmokeType(), smokePosition, subTrainRender.getSmokeIterations(), time);
			}
			else {
				renderSmokeFX(cart, (yaw), pitch, subTrainRender.getSmokeType(), smokePosition, subTrainRender.getSmokeIterations(), time);
			}
		}
		if (cart.hasExplosion())
		{
			SubTrainRenderRecord subTrainRender = cart.getSubTrainRenderRecordSpec();
			if (cart.bogieLoco != null)// || cart.bogieUtility[0]!=null){
            {
				renderExplosionFX(cart, 90 + cart.rotationYawClientReal, (float) cart.anglePitchClient, subTrainRender.getExplosionType(), subTrainRender.getExplosionFX(), subTrainRender.getExplosionFXIterations());
			}
			else {
				renderExplosionFX(cart, yaw, pitch, subTrainRender.getExplosionType(), subTrainRender.getExplosionFX(), subTrainRender.getExplosionFXIterations());
			}
		}
		GL11.glEnable(GL11.GL_LIGHTING);
		GL11.glPopMatrix();
	}

	/**
	 * Draws one complete rolling-stock model traversal while preserving batching and special modes.
	 * The active {@link TmtTranslucencyContext} determines whether TMT parts emit their normal
	 * geometry or only their cached partial-alpha faces.
	 *
	 * @param cart stock whose shared model instance and special render mode are evaluated
	 */
	static void renderModelGeometry(EntityRollingStock cart)
	{
		switch (cart.specialRenderMode)
		{
			case 0:
				ModelRendererTurboBatch.begin(cart.modelInstance, cart);
				try
				{
					ModelRendererTurboBatch.renderStaticBodySources(
						cart.modelInstance, cart, 0.0625F, false);
					cart.modelInstance.render(
						cart, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F);
				}
				finally
				{
					ModelRendererTurboBatch.end();
				}
				break;
			case 100: // Only used for AbstractRotarySnowPlow
				ModelRendererTurboBatch.begin(cart.modelInstance, cart);
				try
				{
					ModelRendererTurboBatch.renderStaticBodySources(
						cart.modelInstance, cart, 0.0625F, false);
					ModelRendererTurboBatch.renderRotaryGroup(
						cart.modelInstance, (AbstractRotarySnowPlow)cart, 0.0625F, false);
					cart.modelInstance.render(
						cart, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F);
				}
				finally
				{
					ModelRendererTurboBatch.end();
				}
				break;
		}
	}

	/** Frame-rate-independent pitch smoothing. */
	private static float smoothPitch(EntityRollingStock cart, float targetDeg) {
		long now = Minecraft.getSystemTime();
		if (cart.smoothedPitchTimeMs == 0L || now - cart.smoothedPitchTimeMs > 500L) {
			cart.smoothedPitchDeg = targetDeg; // first frame, or back in view after a gap
		}
		else {
			float dt = (now - cart.smoothedPitchTimeMs) / 1000.0F;

			// Visual speed in blocks per second, from this tick's client step.
			double dx = cart.posX - cart.lastTickPosX;
			double dz = cart.posZ - cart.lastTickPosZ;
			float speedBps = (float) (Math.sqrt(dx * dx + dz * dz) * 20.0D);

			// Constant lag distance: faster train => shorter time constant.
			float tau = speedBps > 0.01F ? PITCH_LAG_BLOCKS / speedBps : PITCH_TAU_MAX;
			tau = Math.max(PITCH_TAU_MIN, Math.min(PITCH_TAU_MAX, tau));

			// Large gaps are real slope changes: follow them faster at any speed.
			float err = Math.abs(targetDeg - cart.smoothedPitchDeg);
			float boost = Math.max(0.0F, Math.min(1.0F, (err - 1.0F) / 3.0F));
			tau = Math.max(0.01F, tau * (1.0F - 0.7F * boost)); // down to 30% of tau at 4+ degrees

			float alpha = 1.0F - (float) Math.exp(-dt / tau);
			cart.smoothedPitchDeg += (targetDeg - cart.smoothedPitchDeg) * alpha;
		}
		cart.smoothedPitchTimeMs = now;
		return cart.smoothedPitchDeg;
	}

	/** Holds the pitch sign steady; a new sign must persist for a while, while moving, before it is accepted. */
	private static float latchPitchSign(EntityRollingStock cart, float rawSign, boolean moving) {
		long now = Minecraft.getSystemTime();
		if (cart.pitchSignLatched == 0.0F) {
			cart.pitchSignLatched = rawSign;
			cart.pitchSignCandidate = rawSign;
			cart.pitchSignSinceMs = now;
			return rawSign;
		}
		if (rawSign == cart.pitchSignLatched || !moving) {
			cart.pitchSignCandidate = cart.pitchSignLatched;
			cart.pitchSignSinceMs = now;
		}
		else if (rawSign != cart.pitchSignCandidate) {
			System.out.println("[PITCH SIGN] raw=" + rawSign + " latched=" + cart.pitchSignLatched
					+ " yawReal=" + cart.rotationYawClientReal + " reverse=" + cart.isClientInReverse
					+ " moving=" + moving + " pitchDeg=" + (cart.anglePitchClient / 60.0));
			cart.pitchSignCandidate = rawSign;
			cart.pitchSignSinceMs = now;
		}
		else if (now - cart.pitchSignSinceMs > 400L) {
			cart.pitchSignLatched = rawSign;
		}
		return cart.pitchSignLatched;
	}

	private static void renderSmokeFX(EntityRollingStock cart, float yaw, float pitch, String smokeType, ArrayList<double[]> smokeFX, int smokeIterations, float time) {
		if(cart instanceof Locomotive &&((Locomotive)cart).isLocoTurnedOn() == false){return;}
		if(Math.abs(pitch)>30)
        {return;
        }
		//if (pitch != 0 && !hasSmokeOnSlopes) { return; }
		if ((cart instanceof Locomotive && ((Locomotive) cart).getFuel() > 0) || (cart instanceof EntityTracksBuilder && ((EntityTracksBuilder) cart).getFuel() > 0)) {
			int r = random.nextInt(10 * smokeIterations);
			double speed = 0;
			if (cart instanceof Locomotive)
            { speed = ((Locomotive) cart).getSpeed();
            }
			if (r < ((smokeIterations * 4) + (speed * 5))) {
				double rotatedvec[];
				for (int j = 0; j < smokeIterations; j++) {


					for (double[] explosion : smokeFX) {
						rotatedvec = rotatePointF(explosion[0], explosion[1], explosion[2], pitch, yaw);
						cart.worldObj.spawnParticle(smokeType,
								cart.posX + rotatedvec[0], cart.posY + rotatedvec[1], cart.posZ +rotatedvec[2],
								0,0,0);
					}
				}
			}
		}
	}
	public static final float radianF = (float) Math.PI / 180.0f;
	public static double[] rotatePointF(double x, double y, double z, float pitch, float yaw) {
		double[] xyz = new double[]{x,y,z};
		float sin, cos;
		//rotate pitch
		if (pitch != 0.0F) {
			pitch *= radianF;
			cos = MathHelper.cos(pitch);
			sin = MathHelper.sin(pitch);

			xyz[0] = (y * sin) + (x * cos);
			xyz[1] = (y * cos) - (x * sin);
		}
		//rotate yaw
		if (yaw != 0.0F) {
			yaw *= radianF;
			cos = MathHelper.cos(yaw);
			sin = MathHelper.sin(yaw);

			xyz[0] = (x * cos) - (z * sin);
			xyz[2] = (x * sin) + (z * cos);
		}

		return xyz;
	}


	private static void renderExplosionFX(EntityRollingStock cart, float yaw, float pitch, String explosionType, ArrayList<double[]> explosionFX, int explosionFXIterations) {
		if(cart instanceof Locomotive &&((Locomotive)cart).isLocoTurnedOn() == false)
        {return;
        }
		float yawMod = yaw % 360;
		double pitchRads = Math.toDegrees(pitch);
		//if (pitch != 0 && !hasSmokeOnSlopes) { return; }
		if(Math.abs(pitch)>30)
        {return;
        }
		if (cart instanceof Locomotive && ((Locomotive) cart).getFuel() > 0) {
			int r = random.nextInt(300);
			if (r < (explosionFXIterations * 10)) {
				for (int j = 0; j < explosionFXIterations; j++) {
					if (yawMod == 180) {
						for (double[] explosion : explosionFX) {
							cart.worldObj.spawnParticle(explosionType, cart.posX - explosion[0], cart.posY + explosion[1] + ((Math.tan(pitchRads)* 4  * -explosion[1])), cart.posZ + explosion[2], 0.0D, 0.0D, 0.0D);
							cart.worldObj.spawnParticle(explosionType, cart.posX - explosion[0], cart.posY + explosion[1] + ((Math.tan(pitchRads)* 4  * -explosion[1])), cart.posZ - explosion[2], 0.0D, 0.0D, 0.0D);
						}
					}
					else
                    { if (yawMod == 90) {
						for (double[] explosion : explosionFX) {
							cart.worldObj.spawnParticle(explosionType, cart.posX + explosion[2], cart.posY + explosion[1] + ((Math.tan(pitchRads)*4 * -explosion[1])), cart.posZ + explosion[0], 0.0D, 0.0D, 0.0D);
							cart.worldObj.spawnParticle(explosionType, cart.posX - explosion[2], cart.posY + explosion[1] + ((Math.tan(pitchRads)*4 * -explosion[1])), cart.posZ + explosion[0], 0.0D, 0.0D, 0.0D);
						}
					}
					else
                        { if (yawMod == 0) {
						for (double[] explosion : explosionFX) {
							cart.worldObj.spawnParticle(explosionType, cart.posX + explosion[0], cart.posY + explosion[1] + ((Math.tan(pitchRads)*4 * -explosion[1])), cart.posZ + explosion[2], 0.0D, 0.0D, 0.0D);
							cart.worldObj.spawnParticle(explosionType, cart.posX + explosion[0], cart.posY + explosion[1] + ((Math.tan(pitchRads)*4 * -explosion[1])), cart.posZ - explosion[2], 0.0D, 0.0D, 0.0D);
						}
					}
					else
                            { if (yawMod == -90) {
						for (double[] explosion : explosionFX) {
							cart.worldObj.spawnParticle(explosionType, cart.posX + explosion[2], cart.posY + explosion[1] + ((Math.tan(pitchRads)*4 * -explosion[1])), cart.posZ - explosion[0], 0.0D, 0.0D, 0.0D);
							cart.worldObj.spawnParticle(explosionType, cart.posX - explosion[2], cart.posY + explosion[1] + ((Math.tan(pitchRads)*4 * -explosion[1])), cart.posZ - explosion[0], 0.0D, 0.0D, 0.0D);
						}
					}
				}
			}
		}
	}
            }
        }
    }

	@Override
	public void doRender(Entity par1Entity, double x, double y, double d2, float yaw, float time)
	{
		renderTheMinecart((EntityRollingStock) par1Entity, x, y, d2, yaw, time, renderModeGUI);
	}



	//@Override
	protected ResourceLocation getEntityTexture(Entity entity) {
		return getTexture(entity);
	}

	private static Cache<String, ResourceLocation> cache = CacheBuilder.newBuilder()
			.maximumSize(100)
			.expireAfterWrite(10, TimeUnit.MINUTES)
			.build();

	public static ResourceLocation getTexture(Entity entity)
	{
		EntityRollingStock entityStock = (EntityRollingStock) entity;
		ResourceLocation temp = cache.getIfPresent(entity.getClass().getName() + "_COLOR_" + entityStock.getColorAsString());
		if (temp == null)
		{
			ITrainRenderRecord renderEnumEntry = entityStock.getRenderSpec();
			temp = renderEnumEntry.getTextureFile(entityStock.getColorAsString());
			cache.put(entity.getClass().getName() + "_COLOR_" + entityStock.getColorAsString(), temp);
		}

		return temp;

	}

	private static boolean renderModeGUI = false;
	private static boolean renderGUIFullBright = false;

	/**
	 * @author 02skaplan
	 * @param renderModeGUI GUI lighting flag
	 * 	<p>Flag of whether to allow in-game lighting conditions to effect light levels of rendered entity.
	 *  <b>Set to true if rendering in a GUI and set back to false when done.</b></p>
	 */
	public static void setRenderModeGUI(boolean renderModeGUI) {
		RenderRollingStock.renderModeGUI = renderModeGUI;
	}

	/**
	 * @param renderGUIFullBright Flag of whether to allow any lighting on a rendered entity. This will cause the entity to render
	 * unnaturally bright, which may or may not be desired.
	 */
	public static void setRenderGUIFullBright(boolean renderGUIFullBright) {
		RenderRollingStock.renderGUIFullBright = renderGUIFullBright;
	}
}

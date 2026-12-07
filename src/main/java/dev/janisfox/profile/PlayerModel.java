package dev.janisfox.profile;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.yggdrasil.ProfileResult;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;

/**
 * A rotatable 3D player for the profile viewer: the player's real skin (fetched from Mojang's session server, cached per
 * UUID) wearing the given armor and holding the given item. Drag to turn it, the head follows the cursor.
 *
 * <p>In a world the model is a client-only {@link RemotePlayer} that is never added to the level, drawn like the
 * inventory screen draws the local player, so armor, skull helmets and the cape render. Without a world it falls back
 * to the bare skin.
 */
public class PlayerModel extends UIComponent<PlayerModel> {
	private static final Map<UUID, CompletableFuture<Supplier<PlayerSkin>>> SKINS = new ConcurrentHashMap<>();

	private final UUID uuid;
	private final String name;
	private Supplier<PlayerSkin> skin;
	private static final java.util.concurrent.atomic.AtomicInteger NEXT_ID = new java.util.concurrent.atomic.AtomicInteger(-1_000_000);

	private RemotePlayer entity;
	private Model.Simple wide, slim;
	private ItemStack[] armor = new ItemStack[4];
	private ItemStack hand = ItemStack.EMPTY;
	private float yaw = -25, pitch = 0;
	private boolean turning;

	public PlayerModel(UUID uuid, String name) {
		this.uuid = uuid;
		this.name = name == null || name.length() > 16 ? "player" : name;
		for (int i = 0; i < 4; i++) armor[i] = ItemStack.EMPTY;
		requestSkin();
	}

	/** @param armorTopDown helmet, chestplate, leggings, boots (missing entries are empty) */
	public PlayerModel equip(List<ItemStack> armorTopDown, ItemStack hand) {
		for (int i = 0; i < 4; i++) armor[i] = armorTopDown != null && i < armorTopDown.size() && armorTopDown.get(i) != null ? armorTopDown.get(i) : ItemStack.EMPTY;
		this.hand = hand == null ? ItemStack.EMPTY : hand;
		if (entity != null) applyEquipment();
		return this;
	}

	private void requestSkin() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getUUID().equals(uuid)) {
			skin = mc.player::getSkin;
			return;
		}
		SKINS.computeIfAbsent(uuid, id -> CompletableFuture
			.supplyAsync(() -> {
				ProfileResult r = mc.services().sessionService().fetchProfile(id, false);
				return r == null ? null : r.profile();
			}, Util.nonCriticalIoPool())
			.thenApplyAsync(profile -> profile == null ? null : mc.getSkinManager().createLookup(profile, false), Http.CLIENT_THREAD)
			.exceptionally(e -> {
				Kumoe.LOGGER.debug("Skin lookup for {} failed", id, e);
				return null;
			}))
			.thenAcceptAsync(s -> {
				if (s != null) skin = s;
			}, Http.CLIENT_THREAD);
	}

	private PlayerSkin currentSkin() {
		PlayerSkin s = skin == null ? null : skin.get();
		return s != null ? s : DefaultPlayerSkin.get(uuid);
	}

	private RemotePlayer entity() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		if (entity == null || entity.level() != mc.level) {
			entity = new RemotePlayer(mc.level, new GameProfile(uuid, name)) {
				@Override
				public PlayerSkin getSkin() {
					return currentSkin();
				}

				@Override
				public boolean isModelPartShown(PlayerModelPart part) {
					return true;
				}
			};
			// never added to the level, so no id gets assigned; renderers read it (item models, glow). Negative ids
			// can't clash with server-assigned ones.
			entity.setId(NEXT_ID.getAndDecrement());
			applyEquipment();
		}
		return entity;
	}

	private void applyEquipment() {
		entity.setItemSlot(EquipmentSlot.HEAD, armor[0]);
		entity.setItemSlot(EquipmentSlot.CHEST, armor[1]);
		entity.setItemSlot(EquipmentSlot.LEGS, armor[2]);
		entity.setItemSlot(EquipmentSlot.FEET, armor[3]);
		entity.setItemSlot(EquipmentSlot.MAINHAND, hand);
	}

	// ---------------------------------------------------------------- input

	@Override
	protected boolean onClick(double mx, double my, int button) {
		turning = button == 0;
		return turning;
	}

	@Override
	public void onDrag(double mx, double my, int button, double dx, double dy) {
		yaw = Mth.wrapDegrees(yaw - (float) dx * 2.5f);
		pitch = Mth.clamp(pitch - (float) dy * 1.5f, -35f, 35f);
	}

	@Override
	public void onRelease(double mx, double my, int button) {
		turning = false;
	}

	// ---------------------------------------------------------------- rendering

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		// soft floor shadow
		int cx = x + width / 2, floorY = y + height - 8;
		Draw.rect(g, cx - width / 4, floorY, width / 2, 2, Colors.withAlpha(t.accent(), 0x30));
		Draw.rect(g, cx - width / 6, floorY + 2, width / 3, 1, Colors.withAlpha(t.accent(), 0x18));

		RemotePlayer e = entity();
		if (e == null) {
			drawSkinOnly(g);
			return;
		}
		e.tickCount = (int) (System.currentTimeMillis() / 50);
		EntityRenderState state = extract(e);
		float headYaw = (float) Math.atan((cx - mouseX) / 60.0) * 25f;
		float headPitch = (float) Math.atan((y + height / 4f - mouseY) / 60.0) * 20f;
		if (turning) headYaw = headPitch = 0;
		if (state instanceof LivingEntityRenderState living) {
			living.bodyRot = 180f + yaw;
			living.yRot = Mth.clamp(headYaw, -40f, 40f);
			living.xRot = -headPitch;
			living.boundingBoxWidth /= living.scale;
			living.boundingBoxHeight /= living.scale;
			living.scale = 1f;
		}
		state.nameTag = null;
		Quaternionf xRot = new Quaternionf().rotateX(pitch * Mth.DEG_TO_RAD);
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(xRot);
		float size = height / 2.35f;
		Vector3f translation = new Vector3f(0f, state.boundingBoxHeight / 2f + 0.0625f, 0f);
		g.entity(state, size, translation, rotation, xRot, x, y, x + width, y + height);
	}

	@SuppressWarnings("unchecked")
	private static EntityRenderState extract(LivingEntity entity) {
		EntityRenderer<? super LivingEntity, ?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
		EntityRenderState state = renderer.createRenderState(entity, 1f);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		return state;
	}

	private void drawSkinOnly(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (wide == null) {
			wide = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), RenderTypes::entityTranslucent);
			slim = new Model.Simple(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), RenderTypes::entityTranslucent);
		}
		PlayerSkin s = currentSkin();
		float scale = 0.97f * height / 2.125f;
		g.skin(s.model() == PlayerModelType.SLIM ? slim : wide, s.body().texturePath(), scale, pitch, -yaw, -1.0625f,
			x, y, x + width, y + height);
	}
}

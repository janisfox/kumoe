package dev.janisfox.dungeons.puzzles;

import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import net.minecraft.client.multiplayer.ClientLevel;

/** One puzzle solver: active while the player is in the room called {@link #room()}. */
interface Solver {
	/** Room name in the room list. */
	String room();

	boolean enabled();

	/** The player entered the room (or it was located). Blocks may still be unloaded: do {@link #tick} work for retries. */
	void enter(RoomInfo.Located loc, ClientLevel level);

	/** About every 5 ticks while in the room. */
	default void tick(RoomInfo.Located loc, ClientLevel level) {}

	void render(WorldRender.Ctx ctx, RoomInfo.Located loc);

	/** Left the room or a new dungeon started. */
	void reset();
}

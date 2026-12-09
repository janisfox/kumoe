package dev.janisfox.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** HOTM on the profile viewer's Mining page, for the current skill-tree API layout and the older one. */
class ProfilePagesMiningTest {
	private static List<ProfilePages.Row> hotm(String member) {
		JsonObject m = JsonParser.parseString(member).getAsJsonObject();
		return ProfilePages.mining(m).getFirst().rows();
	}

	@Test
	void readsTheSkillTree() {
		// as in a real 2026 profile: XP and spent tokens in skill_tree, mining_core.tokens = unspent
		var rows = hotm("""
			{"mining_core": {"tokens": 1},
			 "skill_tree": {"experience": {"mining": 5850.0, "foraging": 230.0}, "tokens_spent": {"mountain": 3}}}""");
		assertEquals("HOTM level 2", rows.get(0).label());
		assertEquals("1 available / 3 spent", rows.get(1).value());
	}

	@Test
	void reachesTierTen() {
		assertEquals("HOTM level 10", hotm("{\"mining_core\": {}, \"skill_tree\": {\"experience\": {\"mining\": 2000000}}}").get(0).label());
	}

	@Test
	void keepsTheOldLayout() {
		var rows = hotm("{\"mining_core\": {\"experience\": 40000, \"tokens\": 10, \"tokens_spent\": 6}}");
		assertEquals("HOTM level 4", rows.get(0).label());
		assertEquals("4 available / 6 spent", rows.get(1).value());
	}
}

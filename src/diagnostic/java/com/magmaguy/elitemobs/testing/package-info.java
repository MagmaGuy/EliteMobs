/**
 * Automated batch testing framework for the EliteMobs skill system.
 * <p>
 * <b>How It Works:</b>
 * <ol>
 *   <li>Groups all skills by weapon type (SWORDS, AXES, BOWS, etc.)</li>
 *   <li>For each weapon type, spawns a single training dummy</li>
 *   <li>Tests all levels (10, 20, 30... 100) with all skills active simultaneously</li>
 *   <li>Verifies attribute skills and kill-banked stacks per unlock level, and compares damage with and
 *   without the skills</li>
 * </ol>
 * <p>
 * <b>0-Tick Trick:</b>
 * For melee/armor skills, 200 attacks happen in a single tick by:
 * <ul>
 *   <li>Clearing damage cooldowns through the native adapter before each attack</li>
 *   <li>Resetting skill cooldowns (endCooldown()) before each attack</li>
 * </ul>
 * <p>
 * <b>Key Classes:</b>
 * <ul>
 *   <li>{@link com.magmaguy.elitemobs.testing.SkillSystemTest} - Main test orchestrator</li>
 *   <li>{@link com.magmaguy.elitemobs.testing.CombatSimulator} - Spawns dummies, simulates attacks</li>
 *   <li>{@link com.magmaguy.elitemobs.testing.CombatTestLog} - Logs test results to file</li>
 *   <li>{@link com.magmaguy.elitemobs.testing.TestReport} - Aggregates results for display</li>
 * </ul>
 * <p>
 * <b>Diagnostic source set:</b>
 * This suite lives in {@code src/diagnostic/java}. It compiles against the plugin but is not part of the
 * EliteMobs jar or its Maven publication, and nothing in the plugin registers it, so its
 * {@code /em debug combat start|test|cancel|results} commands, recovery listeners and the
 * {@code damage_test_dummy.yml} premade only exist in a build that adds this source set and registers them.
 * <p>
 * <b>Proc Tracking (removed):</b>
 * Production skills no longer count procs and no longer read diagnostic state (test damage and blocking
 * overrides, the Pack Hunter ally override, simulated draw, stance and stack state). Skills that were
 * verified by proc count are reported as skipped; see {@link com.magmaguy.elitemobs.testing.DiagnosticSkillStrategy}.
 * Incoming test hits now go through the live blocking and defence formula, and Multishot, Arrow Rain,
 * Leviathan's Wrath and Storm Caller run their full live effects during the diagnostic.
 */
package com.magmaguy.elitemobs.testing;

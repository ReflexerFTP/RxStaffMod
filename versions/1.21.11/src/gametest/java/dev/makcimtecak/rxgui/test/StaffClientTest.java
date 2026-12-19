package dev.makcimtecak.rxgui.test;

import dev.makcimtecak.rxgui.client.RxStaffScreen;
import dev.makcimtecak.rxgui.client.StaffCheckHud;
import dev.makcimtecak.rxgui.client.StaffLayoutScreen;
import dev.makcimtecak.rxgui.client.feature.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.option.Perspective;
import net.minecraft.text.Text;

/**
 * Preview build in a real singleplayer world (run with -Ppreview): the check mark above the player (F5),
 * advertising highlighted in chat, a check phrase sent with placeholders, the mute list opened on rule 2.8,
 * and the reworked pages.
 */
public class StaffClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        check(StaffPreview.ENABLED, "run with -Ppreview: the test needs the preview data");
        ctx.runOnClient(c -> {
            StaffConfig config = StaffConfig.get();
            config.language = "ru";
            config.soundsEnabled = false;
            config.playerMarksEnabled = true;
            config.chatAdsEnabled = true;
            config.chatHighlightEnabled = true;
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            sp.getServer().runCommand("time set day");
            sp.getServer().runCommand("weather clear");
            sp.getServer().runCommand("tp @a 0.5 ~ 0.5 0 10");
            ctx.waitTicks(60);
            check(ctx.computeOnClient(c -> StaffRuntime.allowed()), "preview did not enable the mod");
            check(ctx.computeOnClient(c -> StaffLiveData.check() != null), "no preview check data");

            // 1. Mark above the player in third person.
            ctx.runOnClient(c -> c.options.setPerspective(Perspective.THIRD_PERSON_FRONT));
            ctx.waitTicks(10);
            ctx.takeScreenshot("rxstaff-1-mark");
            ctx.runOnClient(c -> c.options.setPerspective(Perspective.FIRST_PERSON));

            // 2. Advertising and an insult in chat.
            ctx.runOnClient(c -> c.player.networkHandler.sendChatMessage("заходите на мой сервер mc.funcraft.ru, айпи: 192.168.1.20"));
            ctx.waitTicks(10);
            ctx.runOnClient(c -> c.player.networkHandler.sendChatMessage("го в дс discord.gg/abc123"));
            ctx.waitTicks(10);
            ctx.runOnClient(c -> c.player.networkHandler.sendChatMessage("привет, кто идёт в данж?"));
            ctx.waitTicks(10);
            ctx.takeScreenshot("rxstaff-2-chat");

            // 3. A phrase goes out as /msg with the placeholders filled.
            String phrase = StaffPhrases.get().list().get(4);
            check(phrase.contains("{time}"), "default phrase 5 should use {time}: " + phrase);
            String filled = ctx.computeOnClient(c -> StaffPhrases.fill(phrase, "Cheater_228"));
            check(!filled.contains("{time}") && filled.matches(".*\\d+:\\d\\d.*"), "time not filled: " + filled);
            check(ctx.computeOnClient(c -> StaffPhrases.get().send(phrase, "Cheater_228")), "phrase not sent");
            check(!ctx.computeOnClient(c -> StaffPhrases.get().send(phrase, "bad name!")), "invalid name accepted");

            ctx.runOnClient(c -> c.setScreen(RxStaffScreen.phrases()));
            ctx.waitTicks(30);
            ctx.takeScreenshot("rxstaff-3-phrases");

            // 4. A mute from an advertising message opens on rule 2.8.
            ctx.runOnClient(c -> StaffChatHighlight.apply(Text.literal("заходи на play.funtime.su"), "Cheater_228", null, true, false, "test-token"));
            check("2.8".equals(StaffChatHighlight.suggestedRule("test-token")), "no 2.8 suggestion for an advert");
            ctx.runOnClient(c -> c.setScreen(RxStaffScreen.mute("Cheater_228", "test-token")));
            ctx.waitTicks(30);
            ctx.takeScreenshot("rxstaff-4-mute-2.8");

            // 4b. Flood, spam and caps in chat, and the rule a mute opens on.
            ctx.runOnClient(c -> c.setScreen(null));
            ctx.runOnClient(c -> StaffChatSpam.clear());
            ctx.runOnClient(c -> c.player.networkHandler.sendChatMessage("ПРИВЕТ ВСЕМ КАК ДЕЛА"));
            ctx.waitTicks(10);
            ctx.runOnClient(c -> c.player.networkHandler.sendChatMessage("аааааааааааа скучно"));
            ctx.waitTicks(10);
            for (int i = 0; i < 3; i++) { ctx.runOnClient(c -> c.player.networkHandler.sendChatMessage("продаю меч недорого")); ctx.waitTicks(10); }
            ctx.takeScreenshot("rxstaff-4b-flood-chat");
            ctx.runOnClient(c -> { StaffChatSpam.clear(); StaffChatHighlight.apply(Text.literal("ВЫ ВСЕ НУБЫ ТУТ"), "Cheater_228", null, true, true, "caps-token"); });
            check("2.4".equals(StaffChatHighlight.suggestedRule("caps-token")), "no 2.4 suggestion for caps");

            // 4b1. Nicknames with caps or flood in them are not a violation, the rest of the message still is.
            ctx.runOnClient(c -> { StaffNicknames.clear(); StaffNicknames.seen(java.util.List.of("GITARA", "11111111YYYYYY", "xx_xx_xx_xx", "Krampus"), System.currentTimeMillis()); });
            String[][] nicknames = {{"GITARA DS", ""}, {"11111111YYYYYY сколько сеток взять что б ты пошел со мной", ""}, {"11111111yyyyyy го", ""},
                    {"@GITARA, привет", ""}, {"xx_xx_xx_xx го", ""}, {"GITARA ИДИ СЮДА", "2.4"}, {"KRAMPUS привет", "2.4"}, {"GITARAAAAAAAAA", "2.3"},
                    {"GITARA аааааааааа", "2.3"}, {"GITARA GITARA GITARA GITARA", "2.3"}, {"DRAGON привет", "2.4"}, {"22222222ZZ го", "2.3"}};
            for (int i = 0; i < nicknames.length; i++) {
                String body = nicknames[i][0], token = "nick-token-" + i;
                ctx.runOnClient(c -> { StaffChatSpam.clear(); StaffChatHighlight.apply(Text.literal(body), "Cheater_228", null, true, true, token); });
                String rule = StaffChatHighlight.suggestedRule(token);
                String got = rule != null ? rule : String.join(", ", StaffChatHighlight.preselected(token));
                check(body.startsWith("GITARAAAA") ? got.contains("2.3") : got.equals(nicknames[i][1]), "nickname case \"" + body + "\": " + got);
            }
            ctx.runOnClient(c -> StaffNicknames.clear());

            // 4b2. Caps with an insult: caps is ticked, the insult rule is added, one mute for both.
            ctx.runOnClient(c -> { StaffChatSpam.clear(); StaffChatHighlight.apply(Text.literal("ТЫ ДЕБИЛ ПОЛНЫЙ"), "Cheater_228", StaffChatLexicon.get(), true, true, "both-token"); });
            check(StaffChatHighlight.suggestedRule("both-token") == null && StaffChatHighlight.preselected("both-token").equals(java.util.List.of("2.4")),
                    "caps + insult should tick 2.4: " + StaffChatHighlight.preselected("both-token"));
            var insult = StaffRules.chat().stream().filter(r -> r.id().equals("2.1")).findFirst().orElseThrow();
            var caps = StaffRules.chat().stream().filter(r -> r.id().equals("2.4")).findFirst().orElseThrow();
            String both = StaffRule.muteCommand(java.util.List.of(insult, caps), "Cheater_228").orElse("");
            check(both.equals("/tempmute Cheater_228 90m 2.1, 2.4"), "combined mute: " + both);
            check(StaffRule.muteDuration(java.util.List.of(insult, caps)).equals("1h 30m"), "combined duration");
            check(StaffRule.muteCommand(java.util.List.of(caps), "Cheater_228").orElse("").equals("/tempmute Cheater_228 30m 2.4"), "single rule unchanged");
            check(StaffRule.muteCommand(java.util.List.of(insult, caps), "bad name!").isEmpty(), "invalid name accepted");
            check(ctx.computeOnClient(c -> StaffRuntime.punishMute(java.util.List.of(insult, caps), "Cheater_228")), "combined mute not sent");
            ctx.runOnClient(c -> c.setScreen(RxStaffScreen.mute("Cheater_228", "both-token")));
            ctx.waitTicks(20);
            check(ctx.computeOnClient(c -> c.currentScreen instanceof RxStaffScreen s ? s.pickedRules() : java.util.List.of()).equals(java.util.List.of("2.4")), "mute screen did not tick 2.4");
            ctx.takeScreenshot("rxstaff-4b2-mute-caps-insult");
            ctx.runOnClient(c -> { StaffChatSpam.clear(); StaffChatHighlight.apply(Text.literal("ЗАХОДИ НА PLAY.FUNTIME.SU"), "Cheater_228", null, true, true, "two-token"); });
            check(StaffChatHighlight.preselected("two-token").equals(java.util.List.of("2.8", "2.4")), "advert + caps: " + StaffChatHighlight.preselected("two-token"));
            ctx.runOnClient(c -> c.setScreen(RxStaffScreen.mute("Cheater_228", "two-token")));
            ctx.waitTicks(20);
            ctx.takeScreenshot("rxstaff-4b3-mute-two-rules");
            ctx.runOnClient(c -> c.setScreen(null));

            // 4c. Check reminders: one minute, time up, re-armed by added time.
            String steps = ctx.computeOnClient(c -> {
                StringBuilder out = new StringBuilder();
                long[] remaining = {120_000, 61_000, 59_000, 30_000, 0, 0, 300_000, 50_000};
                for (long r : remaining) out.append(StaffCheckReminder.update("Tester", r)).append(' ');
                StaffCheckReminder.announce(StaffCheckReminder.Alert.MINUTE, "Tester");
                return out.toString().trim();
            });
            check(steps.equals("NONE NONE MINUTE NONE TIME_UP NONE NONE MINUTE"), "reminder steps: " + steps);
            ctx.waitTicks(4);
            ctx.takeScreenshot("rxstaff-4c-reminder");

            // 4d. Report periods: the mod pages through the queue itself (RxReport unchanged).
            ctx.runOnClient(c -> c.setScreen(RxStaffScreen.category("Reports")));
            ctx.waitTicks(60);
            check(ctx.computeOnClient(c -> StaffLiveData.total()) == 45, "all-time total: " + ctx.computeOnClient(c -> StaffLiveData.total()));
            int[][] expected = {{3, 37, 2}, {2, 12, 1}, {1, -1, 1}, {0, 45, 3}};
            for (int[] e : expected) {
                ctx.runOnClient(c -> StaffLive.period(e[0]));
                for (int t = 0; t < 100 && ctx.computeOnClient(c -> StaffLiveData.periodLoading()); t++) ctx.waitTicks(2);
                ctx.waitTicks(10);
                int total = ctx.computeOnClient(c -> StaffLiveData.total()), pages = ctx.computeOnClient(c -> StaffLiveData.pages());
                System.out.println("[RxStaff test] period " + e[0] + ": " + total + " players, " + pages + " pages");
                if (e[1] >= 0) check(total == e[1] && pages == e[2], "period " + e[0] + ": " + total + "/" + pages);
                else check(total >= 5 && total <= 6, "24h total: " + total);
                if (e[0] == 3) {
                    check(ctx.computeOnClient(c -> StaffLiveData.reports().size()) == 20, "30d first page size");
                    ctx.runOnClient(c -> StaffLive.browse(1, 1, 0));
                    check(ctx.computeOnClient(c -> StaffLiveData.reports().size()) == 17, "30d second page size");
                    check(ctx.computeOnClient(c -> StaffLiveData.waitingAll()) == 45, "badge must stay on the live queue");
                    ctx.runOnClient(c -> StaffLive.browse(0, 1, 0));
                }
                if (e[0] == 2) ctx.takeScreenshot("rxstaff-4d-reports-7days");
            }

            // 4d2. Reports are cleared after a check: a free player, one from the last queue page, not another moderator's, not on start, not when off.
            String other = java.util.UUID.nameUUIDFromBytes("other".getBytes()).toString();
            ctx.runOnClient(c -> { StaffConfig.get().resetReportsAfterCheck = true; StaffPreview.assign("ToxicGuy", other, "Moder_Alex"); StaffLive.browse(1, 0, 0); });
            ctx.waitTicks(20);
            String[][] checks = {{"ПРОВЕРКА › Проверка игрока SpamBot_01 начата на 15 мин.", "45"}, {"ПРОВЕРКА › Проверка игрока Cheater_228 завершена.", "44"},
                    {"ПРОВЕРКА › Наказание для Player_140 выдано: Читы", "43"}, {"ПРОВЕРКА › Проверка игрока Player_140 завершена.", "43"},
                    {"ПРОВЕРКА › Проверка игрока ToxicGuy завершена.", "43"}, {"ПРОВЕРКА › Проверка игрока Nobody_1 завершена.", "43"}};
            for (String[] step : checks) {
                ctx.runOnClient(c -> StaffCaseRuntime.serverMessage(Text.literal(step[0]), false));
                for (int t = 0; t < 150 && !ctx.computeOnClient(c -> StaffReportReset.idle()); t++) ctx.waitTicks(2);
                check(ctx.computeOnClient(c -> StaffReportReset.idle()), "reset did not finish: " + step[0]);
                ctx.waitTicks(20);
                int left = ctx.computeOnClient(c -> StaffLiveData.total());
                check(left == Integer.parseInt(step[1]), step[0] + " -> " + left + " in the queue");
                check(ctx.computeOnClient(c -> StaffLiveData.page()) == 1 && ctx.computeOnClient(c -> StaffLiveData.sort()) == 0, "the visible queue page moved");
            }
            check(ctx.computeOnClient(c -> StaffLiveData.mine()) == 0, "a claim was left behind");
            ctx.runOnClient(c -> { StaffConfig.get().resetReportsAfterCheck = false; StaffCaseRuntime.serverMessage(Text.literal("ПРОВЕРКА › Проверка игрока XrayMiner завершена."), false); });
            check(ctx.computeOnClient(c -> StaffReportReset.idle()), "reset ran while switched off");
            ctx.runOnClient(c -> { StaffConfig.get().resetReportsAfterCheck = true; c.setScreen(null); });
            ctx.waitTicks(5);
            ctx.takeScreenshot("rxstaff-4d2-reset-notices");
            ctx.runOnClient(c -> c.setScreen(RxStaffScreen.check("Cheater_228")));
            ctx.waitTicks(30);
            ctx.takeScreenshot("rxstaff-4d3-check-switch");
            ctx.runOnClient(c -> c.setScreen(null));

            // 4e. Discord Rich Presence on the real Discord client, if one is running.
            for (int t = 0; t < 30 && !ctx.computeOnClient(c -> StaffDiscord.status()).equals("on") && !ctx.computeOnClient(c -> StaffDiscord.status()).equals("no-discord"); t++) ctx.waitTicks(20);
            String discord = ctx.computeOnClient(c -> StaffDiscord.status());
            System.out.println("[RxStaff test] discord: " + discord + " | " + ctx.computeOnClient(c -> StaffDiscord.lastReply()));
            check(discord.equals("on") || discord.equals("no-discord"), "Discord refused the presence: " + discord);
            check(ctx.computeOnClient(c -> StaffDiscord.rankIcon("Ст.Модер")).equals("senior-moder") && ctx.computeOnClient(c -> StaffDiscord.rankIcon("Стажёр")).equals("trainee")
                    && ctx.computeOnClient(c -> StaffDiscord.rankIcon("Деп.Куратор")).equals("deputy-curator") && ctx.computeOnClient(c -> StaffDiscord.rankIcon("Главный")).equals("staff"), "rank icons");
            ctx.runOnClient(c -> StaffConfig.get().discordStatusEnabled = false);
            for (int t = 0; t < 15 && !ctx.computeOnClient(c -> StaffDiscord.status()).equals("off"); t++) ctx.waitTicks(20);
            check(ctx.computeOnClient(c -> StaffDiscord.status()).equals("off"), "presence not cleared");

            // 5. Only (muted) is left next to messages.
            String decorated = ctx.computeOnClient(c -> StaffChatMessages.decorate(Text.literal("hi"), "Cheater_228", true, 0xFFFFFF, "").getString());
            check(decorated.contains("(muted)") && !decorated.contains("(Copy)") && !decorated.contains("(Карточка)"), "chat buttons: " + decorated);

            // 6. Drag the check HUD in the layout editor with the real mouse handlers.
            ctx.runOnClient(c -> { StaffConfig config = StaffConfig.get(); config.hudX = config.hudY = config.toastX = config.toastY = -1; config.checkHudCorner = 0; });
            ctx.runOnClient(c -> c.setScreen(new StaffLayoutScreen()));
            ctx.waitTicks(10);
            ctx.runOnClient(c -> {
                double toGui = StaffCheckHud.scale(c) / c.getWindow().getScaleFactor();
                double x = (24 + 100) * toGui, y = (28 + 50) * toGui;
                var screen = (dev.makcimtecak.rxgui.client.RxCompatScreen) c.currentScreen;
                screen.mouseClicked(x, y, 0);
                screen.mouseDragged(x + c.getWindow().getScaledWidth() * .5, y + c.getWindow().getScaledHeight() * .45, 0, 0, 0);
                screen.mouseReleased(x, y, 0);
            });
            float hudX = ctx.computeOnClient(c -> StaffConfig.get().hudX), hudY = ctx.computeOnClient(c -> StaffConfig.get().hudY);
            check(hudX > .3f && hudX < .8f && hudY > .3f && hudY < .8f, "HUD not dragged: " + hudX + ", " + hudY);
            ctx.waitTicks(5);
            ctx.takeScreenshot("rxstaff-5-layout-editor");
            ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(10);
            check(ctx.computeOnClient(c -> c.currentScreen instanceof RxStaffScreen), "Esc should return to the menu");
            ctx.runOnClient(c -> c.setScreen(null));
            ctx.waitTicks(10);
            ctx.takeScreenshot("rxstaff-6-hud-moved");

            // 7. The panel reopens where it was left.
            ctx.runOnClient(c -> { StaffConfig.get().panelX = -140; StaffConfig.get().panelY = 40; c.setScreen(RxStaffScreen.category("Overview")); });
            ctx.waitTicks(30);
            ctx.takeScreenshot("rxstaff-7-panel-moved");
            ctx.runOnClient(c -> { StaffConfig.get().panelX = 0; StaffConfig.get().panelY = 0; });

            for (String page : new String[]{"Moder", "Chat", "Visuals", "Shifts", "Bind"}) {
                ctx.runOnClient(c -> c.setScreen(RxStaffScreen.category(page)));
                ctx.waitTicks(30);
                ctx.takeScreenshot("rxstaff-page-" + page);
            }
            ctx.runOnClient(c -> c.setScreen(null));
            ctx.waitTicks(5);
        }
        System.out.println("[RxStaff test] PASS marks, ad + flood highlight, nicknames, rule suggestions, reminders, report periods, report reset, phrases, no Copy, HUD drag, panel position, pages");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}

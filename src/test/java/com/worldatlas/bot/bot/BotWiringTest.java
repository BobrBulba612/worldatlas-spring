package com.worldatlas.bot.bot;

import com.worldatlas.bot.service.*;
import com.worldatlas.bot.repository.CommandUsageRepository;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.bots.DefaultBotOptions;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Разделы бота должны получить сервисы: иначе бот молчит на любое сообщение. */
class BotWiringTest {

    @Test
    void modulesReceiveServices() {
        UserService users = mock(UserService.class);
        UserStates states = mock(UserStates.class);
        RateLimitService limits = mock(RateLimitService.class);
        WorldAtlasBot bot = new WorldAtlasBot(new DefaultBotOptions(), users, mock(CityService.class),
            mock(LocalizationService.class), mock(TimeService.class), mock(CustomCityService.class),
            mock(ReminderService.class), mock(SupportService.class), mock(LandmarkService.class),
            mock(TelegramRetryService.class), limits, mock(CommandUsageRepository.class),
            mock(ErrorNotifier.class), mock(FeatureFlagService.class), states, mock(DigestService.class),
            mock(UserDataService.class), "test_bot", "1:test");

        for (BotModule module : new BotModule[]{bot.reminders, bot.admin, bot.support, bot.buttons,
                bot.terms, bot.personalData}) {
            assertNotNull(module);
            assertSame(users, module.userService);
            assertSame(states, module.userStates);
            assertSame(limits, module.rateLimitService);
        }
    }
}

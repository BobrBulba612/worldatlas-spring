package com.worldatlas.bot.bot;

import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.extern.slf4j.Slf4j;

import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.CityService;
import com.worldatlas.bot.service.LocalizationService;
import com.worldatlas.bot.service.TimeService;
import com.worldatlas.bot.service.CustomCityService;
import com.worldatlas.bot.service.SupportService;
import com.worldatlas.bot.service.LandmarkService;
import org.telegram.telegrambots.meta.api.methods.menubutton.SetChatMenuButton;
import org.telegram.telegrambots.meta.api.objects.menubutton.MenuButtonWebApp;
import com.worldatlas.bot.entity.SupportMessage;
import com.worldatlas.bot.service.ReminderService;
import com.worldatlas.bot.service.ReminderScheduler;
import com.worldatlas.bot.entity.CustomCity;
import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.service.UserService;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember;
import org.telegram.telegrambots.meta.api.objects.chatmember.ChatMember;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.inlinequery.InlineQuery;
import org.telegram.telegrambots.meta.api.objects.inlinequery.inputmessagecontent.InputTextMessageContent;
import org.telegram.telegrambots.meta.api.objects.inlinequery.result.InlineQueryResult;
import org.telegram.telegrambots.meta.api.objects.inlinequery.result.InlineQueryResultArticle;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.api.methods.AnswerInlineQuery;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeDefault;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeAllPrivateChats;
import com.worldatlas.bot.service.TelegramRetryService;
import com.worldatlas.bot.service.RateLimitService;
import org.springframework.beans.factory.annotation.Value;

@Slf4j
public class WorldAtlasBot extends TelegramLongPollingBot {
    private static final Logger log = LoggerFactory.getLogger(WorldAtlasBot.class);
    final UserService userService;
    final CityService cityService;
    final ReminderService reminderService;
    final SupportService supportService;
    private final LandmarkService landmarkService;
    private final TelegramRetryService retryService;
    final RateLimitService rateLimitService;
    private final com.worldatlas.bot.repository.CommandUsageRepository commandUsageRepository;
    private final com.worldatlas.bot.service.ErrorNotifier errorNotifier;
    private final com.worldatlas.bot.service.FeatureFlagService featureFlagService;
    private final LocalizationService localization;
    private final TimeService timeService;
    private final CustomCityService customCityService;
    private final String botUsername;
    final String botToken;

    final com.worldatlas.bot.service.UserStates userStates;
    private final com.worldatlas.bot.service.DigestService digestService;
    final com.worldatlas.bot.service.UserDataService userDataService;
    private final java.util.concurrent.ExecutorService[] lanes = java.util.stream.IntStream.range(0, 16)
        .mapToObj(i -> java.util.concurrent.Executors.newSingleThreadExecutor())
        .toArray(java.util.concurrent.ExecutorService[]::new);
    private final java.util.concurrent.ExecutorService background = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final java.util.concurrent.ExecutorService photoWorkers = java.util.concurrent.Executors.newFixedThreadPool(4);
    /** chatId -> до какого времени не перепроверять подписку на канал. */
    private final Map<Long, Long> subscribedUntil = new ConcurrentHashMap<>();
    /** город|язык -> file_id уже загруженной в Telegram картинки (отправляется мгновенно). */
    private final Map<String, String> cardPhotoIds = new ConcurrentHashMap<>();
    private int lastUpdateId = 0;
    private static final String STATE_WAITING_CITY = "WAITING_CITY";
    private static final String STATE_WAITING_REMOVE = "WAITING_REMOVE";
    private static final String STATE_WAITING_BROADCAST = "WAITING_BROADCAST";
    private static final String STATE_WAITING_CHANGE_UTC_CUSTOM = "WAITING_CHANGE_UTC_CUSTOM";
    private static final String STATE_WAITING_CHANGE_NAME_CUSTOM = "WAITING_CHANGE_NAME_CUSTOM";
    private static final String STATE_WAITING_HOME_CITY = "WAITING_HOME_CITY";
    private static final String STATE_WAITING_HOME_TZ = "WAITING_HOME_TZ";
    private static final String STATE_SELECTING_LANGUAGE = "SELECTING_LANGUAGE";
    private static final String STATE_WAITING_SUBSCRIPTION = "WAITING_SUBSCRIPTION";
    static final String STATE_WAITING_REMINDER_CITY = "WAITING_REMINDER_CITY";
    private static final String STATE_WAITING_REMINDER_TIME = "WAITING_REMINDER_TIME";
    static final String STATE_WAITING_SUPPORT = "WAITING_SUPPORT";
    private static final String STATE_WAITING_REMINDER_TEXT = "WAITING_REMINDER_TEXT";
    private static final String STATE_WAITING_REMINDER_DAYS = "WAITING_REMINDER_DAYS";
    static final String STATE_WAITING_CUSTOM_CITY_NAME = "WAITING_CUSTOM_CITY_NAME";
    private static final String STATE_WAITING_CUSTOM_CITY_TIMEZONE = "WAITING_CUSTOM_CITY_TIMEZONE";
    private static final String STATE_WAITING_DELETE_CUSTOM_CITY = "WAITING_DELETE_CUSTOM_CITY";
    @Value("${app.owner.secret:}")
    String ownerSecretKey;

    public WorldAtlasBot(DefaultBotOptions options, UserService userService, CityService cityService, LocalizationService localization, TimeService timeService, CustomCityService customCityService, ReminderService reminderService, SupportService supportService, LandmarkService landmarkService, TelegramRetryService retryService, RateLimitService rateLimitService, com.worldatlas.bot.repository.CommandUsageRepository commandUsageRepository, com.worldatlas.bot.service.ErrorNotifier errorNotifier, com.worldatlas.bot.service.FeatureFlagService featureFlagService, com.worldatlas.bot.service.UserStates userStates, com.worldatlas.bot.service.DigestService digestService, com.worldatlas.bot.service.UserDataService userDataService, String botUsername, String botToken) {
        super(options, botToken);
        this.userService = userService;
        this.cityService = cityService;
        this.localization = localization;
        this.timeService = timeService;
        this.customCityService = customCityService;
        this.reminderService = reminderService;
        this.supportService = supportService;
        this.landmarkService = landmarkService;
        this.retryService = retryService;
        this.rateLimitService = rateLimitService;
        this.commandUsageRepository = commandUsageRepository;
        this.errorNotifier = errorNotifier;
        this.featureFlagService = featureFlagService;
        this.userStates = userStates;
        this.digestService = digestService;
        this.userDataService = userDataService;
        this.botUsername = botUsername;
        this.botToken = botToken;

        this.reminders = new ReminderCommands(this);
        this.admin = new AdminCommands(this);
        this.support = new SupportCommands(this);
        this.buttons = new ButtonCommands(this);
        this.terms = new TermsGate(this);
        this.personalData = new DataCommands(this);
    }


    private void setCommands() {
        try {
            // Английские команды (по умолчанию)
            List<BotCommand> englishCommands = Arrays.asList(
                new BotCommand("start", "Start the bot"),
                new BotCommand("search_city", "Search for a city"),
                new BotCommand("view_favorites", "Your favorite cities"),
                new BotCommand("worldclock", "World clock"),
                new BotCommand("convert", "Convert time from home city"),
                new BotCommand("diff", "Time difference between cities"),
                new BotCommand("remind", "Create a reminder"),
                new BotCommand("remind_list", "Your reminders"),
                new BotCommand("delete_remind", "Delete reminder"),
                new BotCommand("home", "Set home city"),
                new BotCommand("digest", "Morning summary of your cities"),
                new BotCommand("create_custom", "Create custom city"),
                new BotCommand("list_custom", "List custom cities"),
                new BotCommand("delete_custom", "Delete custom city"),
                new BotCommand("change_UTC_custom", "Change timezone"),
                new BotCommand("change_name_custom", "Rename city"),
                new BotCommand("lang", "Change language"),
                new BotCommand("download", "Download the app"),
                new BotCommand("donate", "Support with 50 stars"),
                new BotCommand("donate25", "Support with 25 stars"),
                new BotCommand("paysupport", "Payment questions"),
                new BotCommand("terms", "Terms of use"),
                new BotCommand("export", "Download my data"),
                new BotCommand("delete_my_data", "Delete my data"),
                new BotCommand("help", "Bot help"),
                new BotCommand("support", "Contact support"),
                new BotCommand("cancel", "Cancel current action")
            );

            SetMyCommands requestEn = new SetMyCommands();
            requestEn.setCommands(englishCommands);
            requestEn.setScope(new BotCommandScopeAllPrivateChats());
            execute(requestEn);

            // Русские команды (для пользователей с языком "ru")
            List<BotCommand> russianCommands = Arrays.asList(
                new BotCommand("start", "Запустить бота"),
                new BotCommand("search_city", "Найти город"),
                new BotCommand("view_favorites", "Ваши избранные города"),
                new BotCommand("worldclock", "Мировые часы"),
                new BotCommand("convert", "Конвертировать время из домашнего города"),
                new BotCommand("diff", "Разница во времени между городами"),
                new BotCommand("remind", "Создать напоминалку"),
                new BotCommand("remind_list", "Показать напоминалку"),
                new BotCommand("delete_remind", "Удалить напоминалку"),
                new BotCommand("home", "Задать домашний город"),
                new BotCommand("digest", "Утренняя сводка по городам"),
                new BotCommand("create_custom", "Создать пользовательский город"),
                new BotCommand("list_custom", "Список пользовательских городов"),
                new BotCommand("delete_custom", "Удалить пользовательский город"),
                new BotCommand("change_UTC_custom", "Изменить часовой пояс"),
                new BotCommand("change_name_custom", "Переименовать город"),
                new BotCommand("lang", "Сменить язык"),
                new BotCommand("download", "Скачать приложение"),
                new BotCommand("donate", "Поддержать 50 звёздами"),
                new BotCommand("donate25", "Поддержать 25 звёздами"),
                new BotCommand("paysupport", "Вопросы по оплате"),
                new BotCommand("terms", "Пользовательское соглашение"),
                new BotCommand("export", "Скачать мои данные"),
                new BotCommand("delete_my_data", "Удалить мои данные"),
                new BotCommand("help", "Помощь по боту"),
                new BotCommand("cancel", "Отменить текущее действие")
            );

            SetMyCommands requestRu = new SetMyCommands();
            requestRu.setCommands(russianCommands);
            requestRu.setScope(new BotCommandScopeAllPrivateChats());
            requestRu.setLanguageCode("ru");
            execute(requestRu);

            log.info("✅ Команды установлены на двух языках");
        } catch (Exception e) {
            System.out.println("❌ Ошибка установки команд: " + e.getMessage());
            e.printStackTrace();
        }
    }


    @Override
    public void onRegister() {
        try {
            SetChatMenuButton menuBtn = new SetChatMenuButton();
            MenuButtonWebApp webAppBtn = MenuButtonWebApp.builder()
                .text("WorldTimeMap")
                .webAppInfo(new WebAppInfo("https://worldatlas-spring.onrender.com/app/index.html?v=16"))
                .build();
            menuBtn.setMenuButton(webAppBtn);
            execute(menuBtn);
            System.out.println("Menu button set");
        } catch (Exception e) {
            System.out.println("Menu button error: " + e.getMessage());
        }
    }

    @Override
    public String getBotUsername() { return botUsername; }
    @Override
    public String getBotToken() { return botToken; }

    @Override
    public void onUpdateReceived(Update update) {
        // медленный запрос одного пользователя не должен задерживать остальных;
        // сообщения одного чата всегда попадают в одну очередь и идут по порядку
        if (update.hasPreCheckoutQuery()) { processUpdate(update); return; }
        lanes[Math.floorMod(Long.hashCode(updateOwner(update)), lanes.length)]
            .execute(() -> processUpdate(update));
    }

    private static long updateOwner(Update update) {
        if (update.hasMessage()) return update.getMessage().getChatId();
        if (update.hasCallbackQuery()) return update.getCallbackQuery().getFrom().getId();
        if (update.hasInlineQuery()) return update.getInlineQuery().getFrom().getId();
        return update.getUpdateId();
    }

    private void processUpdate(Update update) {
        try {
            if (update.hasPreCheckoutQuery()) { onPreCheckoutQuery(update.getPreCheckoutQuery()); return; }
            if (update.hasMessage() && update.getMessage().getSuccessfulPayment() != null) { handleSuccessfulPayment(update.getMessage()); return; }
            if (update.hasMessage() && update.getMessage().getWebAppData() != null) { handleMessage(update); return; }
            if (update.hasInlineQuery()) { handleInlineQuery(update.getInlineQuery()); return; }
            if (update.hasCallbackQuery()) { handleCallback(update); return; }
            if (update.hasMessage() && update.getMessage().hasText()) { handleMessage(update); }
        } catch (Exception e) { log.error("Error: {}", e.getMessage()); }
    }

    private void handleSuccessfulPayment(Message message) {
        long chatId = message.getChatId();
        var payment = message.getSuccessfulPayment();
        int stars = payment.getTotalAmount();
        User user = userService.findOrCreate(chatId, message.getFrom().getUserName(), message.getFrom().getFirstName(), message.getFrom().getLastName());
        System.out.println("💰 DONATION RECEIVED | chatId=" + maskChatId(chatId) + " | stars=" + stars
            + " | chargeId=" + payment.getTelegramPaymentChargeId());
        notifyAdmin("⭐ Донат: " + stars + "\nВозврат:\n<code>/refund " + chatId + " "
            + com.worldatlas.bot.service.Html.escape(payment.getTelegramPaymentChargeId()) + "</code>");
        sendMsg(chatId, "en".equals(user.getLanguage())
            ? "🎉 <b>Thank you for your support!</b>\n\nYou donated <b>" + stars + " stars</b> to WorldTimeMap. ❤️"
            : "🎉 <b>Спасибо за поддержку!</b>\n\nВы задонатили <b>" + stars + " звёзд</b> в WorldTimeMap. ❤️");
        if (user.getRole() == User.Role.USER) {
            userService.setRole(chatId, User.Role.SUPPORTER);
        }
    }

    // Разделы создаются в конце конструктора: при создании они берут из бота сервисы.
    // Инициализатор прямо здесь сработал бы раньше конструктора, и сервисы были бы null.
    final ReminderCommands reminders;
    final AdminCommands admin;
    final SupportCommands support;
    final ButtonCommands buttons;
    final TermsGate terms;
    final DataCommands personalData;

    /** Удаляет всё о человеке: сначала из памяти (чтобы планировщики не записали обратно), потом из базы. */
    void deleteUserData(long chatId) {
        userStates.remove(chatId);
        digestService.unsubscribe(chatId);
        subscribedUntil.remove(chatId);
        userDataService.delete(chatId);
        userService.forget(chatId);
        reminderService.forgetCache();
    }

    private void handleMessage(Update update) {
        Message message = update.getMessage();
        long chatId = message.getChatId();
        if (message.getText() != null && personalData.handleCommand(chatId, message.getText().trim(),
                message.getFrom().getLanguageCode())) return;
        if (terms.blocksMessage(message)) return;
        // === WebAppData: user clicked city in Mini App ===
        if (message.getWebAppData() != null) {
            String data = message.getWebAppData().getData();
            User wUser = userService.findOrCreate(chatId, message.getFrom().getUserName(), message.getFrom().getFirstName(), message.getFrom().getLastName());
            String wLang = wUser != null ? wUser.getLanguage() : "ru";
            try {
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                java.util.Map<String, Object> map = mapper.readValue(data, java.util.Map.class);
                String cityKey = (String) map.get("city");
                City wCity = cityService.findCity(cityKey);
                if (wCity != null && wUser != null) {
                    String baseMsg = cityService.getCityInfoWithWeather(wCity, wLang, wUser.getTimeFormat(), wUser);

                    sendCityCard(chatId, baseMsg, wCity.getName(), wLang);
                }
            } catch (Exception e) {
                System.out.println("WebAppData error: " + e.getMessage());
            }
            return;
        }
        if (message.getText() == null) return;
        String text = message.getText().trim();
        User user = userService.findOrCreate(chatId, message.getFrom().getUserName(), message.getFrom().getFirstName(), message.getFrom().getLastName());
        if (user == null) return;

        if (user.isBanned()) {
            sendMsg(chatId, "🚫 Вы заблокированы / You are banned");
            return;
        }

        String lang = user.getLanguage();
        // === RATE LIMITING: protect against spam/DDoS ===
        if (!rateLimitService.checkGlobalRateLimit(chatId)) {
            sendMsg(chatId, "en".equals(lang) ?
                "en".equals(lang) ? "⏳ Too many requests. Please wait a minute." : "⏳ Слишком много запросов. Подождите минуту." :
                "⏳ Слишком много запросов. Подождите минуту.");
            return;
        }

        // ==========================================
        // НОВЫЕ КОМАНДЫ (Приоритетная обработка)
        // ==========================================

        // 1. ТЕСТ SENTRY
        if (text.equals("/test_sentry") && chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID) {
            try {
                io.sentry.Sentry.captureMessage("🧪 Test Sentry event from chatId: " + chatId);
                sendMsg(chatId, "✅ Тестовое событие отправлено в Sentry!");
            } catch (Exception e) {
                sendMsg(chatId, "❌ Ошибка: " + e.getMessage());
            }
            return;
        }

        // 2. ABOUT / INFO
        if (text.equals("/about") || text.equals("/info") || text.equals("ℹ️ О боте") || text.equals("ℹ️ About")) {
            String aboutText = BotTexts.about(lang);
            sendMsg(chatId, aboutText);
            return;
        }

        // 3. MEETING
        if (text.startsWith("/meeting ")) {
            String[] cities = text.substring(9).split(",| ");
            StringBuilder sb = new StringBuilder();
            sb.append("🤝 <b>").append("en".equals(lang) ? "Meeting Planner" : "Планировщик встреч").append("</b>\n\n");
            int count = 0;
            for (String cityName : cities) {
                if (cityName.trim().isEmpty()) continue;
                if (count >= 5) break;
                com.worldatlas.bot.entity.City city = cityService.findCity(cityName.trim());
                if (city != null) {
                    java.time.ZonedDateTime now = java.time.ZonedDateTime.now(java.time.ZoneId.of(city.getTimezone()));
                    String timeStr = now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
                    String displayName = cityService.getCityNameLocalized(city, lang);
                    sb.append("• <b>").append(displayName).append("</b>: ").append(timeStr).append("\n");
                    count++;
                }
            }
            if (count == 0) {
                sb.append("en".equals(lang) ? "❌ Cities not found." : "❌ Города не найдены.");
            } else {
                sb.append("\n💡 <i>Разделяйте города пробелами или запятыми</i>");
            }
            sendMsg(chatId, sb.toString());
            return;
        }

        // 4. DONATE (прямой HTTP-запрос к Telegram API через Map, без проблем с экранированием)
        if (text.startsWith("/donate") || text.equals("⭐ Поддержать")) {
            int amount = 5;
            String[] parts = text.trim().split("\\s+");
            if (parts.length > 1) {
                try {
                    int customAmount = Integer.parseInt(parts[1]);
                    if (customAmount >= 1 && customAmount <= 1000) {
                        amount = customAmount;
                    }
                } catch (NumberFormatException ignored) {}
            }

            try {
                java.util.Map<String, Object> payload = new java.util.HashMap<>();
                payload.put("chat_id", chatId);
                payload.put("title", "en".equals(lang) ? "Support WorldTimeMap Bot ☕" : "Поддержать WorldTimeMap Bot ☕");
                payload.put("description", "en".equals(lang) ? "Help keep the bot running!\n\n💡 Type /donate 10 (where 10 is the amount in stars)" : "Помогите боту работать стабильно!\n\n💡 Напишите /donate 10 (где 10 — сумма в звёздах)");
                payload.put("payload", "donate_" + chatId + "_" + System.currentTimeMillis());
                payload.put("currency", "XTR");
                payload.put("provider_token", "");

                java.util.List<java.util.Map<String, Object>> prices = new java.util.ArrayList<>();
                java.util.Map<String, Object> priceItem = new java.util.HashMap<>();
                priceItem.put("label", "Donation");
                priceItem.put("amount", amount);
                prices.add(priceItem);
                payload.put("prices", prices);

                String sendInvoiceUrl = "https://api.telegram.org/bot" + botToken + "/sendInvoice";

                org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
                headers.set("Content-Type", "application/json");
                org.springframework.http.HttpEntity<java.util.Map<String, Object>> entity = new org.springframework.http.HttpEntity<>(payload, headers);

                org.springframework.web.client.RestTemplate rt = new org.springframework.web.client.RestTemplate();
                org.springframework.http.ResponseEntity<String> response = rt.postForEntity(sendInvoiceUrl, entity, String.class);

                if (response.getStatusCode().is2xxSuccessful()) {
                    log.info("✅ Invoice sent successfully for chat {}", chatId);
                } else {
                    throw new RuntimeException("API returned: " + response.getStatusCode());
                }
            } catch (Exception e) {
                log.error("Donate error: {}", e.getMessage());
                String fallbackMsg = "en".equals(lang) ?
                    "💳 <b>Support the project!</b>\n\nSomething went wrong. Please try again later or share the bot with friends!" :
                    "💳 <b>Поддержать проект!</b>\n\nЧто-то пошло не так. Попробуйте позже или просто расскажите о боте друзьям!";
                sendMsg(chatId, fallbackMsg);
            }
            return;
        }
        // ==========================================
        // КОНЕЦ НОВЫХ КОМАНД
        // ==========================================


        if (support.handleReply(chatId, text, user, lang)) return;

        // ========== ПРОВЕРКА ПОДПИСКИ НА КАНАЛ ==========
        if (subscribedUntil.getOrDefault(chatId, 0L) < System.currentTimeMillis()) try {
            org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember getMember =
                new org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember();
            getMember.setChatId("@WorldTimeMap");
            getMember.setUserId(user.getChatId());
            var member = execute(getMember);
            String status = member.getStatus();
            boolean isSubscribed = "member".equals(status) || "administrator".equals(status) || "creator".equals(status);
            if (isSubscribed) subscribedUntil.put(chatId, System.currentTimeMillis() + 10 * 60_000L);

            if (!isSubscribed && !text.equals("/start")) {
                SendMessage subMsg = new SendMessage();
                subMsg.setChatId(chatId);
                subMsg.setText("en".equals(lang) ?
                    "🔒 To use the bot, please subscribe to our channel first!\n\n📢 @WorldTimeMap" :
                    "🔒 Чтобы пользоваться ботом, сначала подпишитесь на наш канал!\n\n📢 @WorldTimeMap");

                org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup markup =
                    new org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup();
                java.util.List<java.util.List<org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton>> keyboard = new java.util.ArrayList<>();
                java.util.List<org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton> row = new java.util.ArrayList<>();
                org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton btn =
                    new org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton();
                btn.setText("en".equals(lang) ? "📢 Subscribe to @WorldTimeMap" : "📢 Подписаться на @WorldTimeMap");
                btn.setUrl("https://t.me/WorldTimeMap");
                row.add(btn);
                keyboard.add(row);

                java.util.List<org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton> row2 = new java.util.ArrayList<>();
                org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton btn2 =
                    new org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton();
                btn2.setText("en".equals(lang) ? "✅ I subscribed" : "✅ Я подписался");
                btn2.setCallbackData("check_subscription");
                row2.add(btn2);
                keyboard.add(row2);

                markup.setKeyboard(keyboard);
                subMsg.setReplyMarkup(markup);
                execute(subMsg);
                return;
            }
        } catch (Exception e) {
            System.out.println("⚠️ Ошибка проверки подписки: " + e.getMessage());
        }

        if (text.equals("/start")) {
            // Проверяем, новый ли это пользователь
            User newUser = userService.getUser(chatId);
            boolean isNewUser = newUser == null || newUser.getLanguage() == null || newUser.getLanguage().isEmpty();

            if (isNewUser) {
                // Онбординг для новых пользователей
                String onboarding = "en".equals(lang) ?
                    "👋 <b>Welcome to World Time Map Bot!</b>\n\n" +
                    "I'll help you track time anywhere in the world.\n\n" +
                    "✨ <b>Quick start:</b>\n" +
                    "1️⃣ Use /search_city to find any city\n" +
                    "2️⃣ Add cities to ⭐ Favorites\n" +
                    "3️⃣ Set ⏰ Reminders for important times\n" +
                    "4️⃣ Create 🏙️ Custom cities with any timezone\n\n" +
                    "💡 <b>Pro tips:</b>\n" +
                    "• Use @WorldTimeMapBot in any chat for inline mode\n" +
                    "• Check /mystats to see your activity\n" +
                    "• Open 🌍 Mini App for full experience\n\n" +
                    "🚀 Ready? Let's start with finding your city!" :
                    "👋 <b>Добро пожаловать в World Time Map Bot!</b>\n\n" +
                    "Я помогу вам отслеживать время в любой точке мира.\n\n" +
                    "✨ <b>Быстрый старт:</b>\n" +
                    "1️⃣ Используйте /search_city для поиска города\n" +
                    "2️⃣ Добавляйте города в ⭐ Избранное\n" +
                    "3️⃣ Устанавливайте ⏰ Напоминания на важное время\n" +
                    "4️⃣ Создавайте 🏙️ Свои города с любым часовым поясом\n\n" +
                    "💡 <b>Полезные советы:</b>\n" +
                    "• Используйте @WorldTimeMapBot в любом чате для inline-режима\n" +
                    "• Проверьте /mystats чтобы увидеть вашу активность\n" +
                    "• Откройте 🌍 Mini App для полного опыта\n\n" +
                    "🚀 Готовы? Начнём с поиска вашего города!";

                sendMsg(chatId, onboarding, getMainMenuKeyboard(lang));
                return;
            }
            if (userService.isSubscribed(chatId)) {
                sendWelcome(chatId, lang);
                return;
            }

            String text_msg = "🚀 <b>Старт!</b>\n\nДобро пожаловать в WorldTimeMap Bot!\n\nДля начала работы выберите язык:";

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<InlineKeyboardButton> row1 = new ArrayList<>();
            row1.add(createInlineButton("🇷🇺 Русский", "start_lang_ru"));
            row1.add(createInlineButton("🇬🇧 English", "start_lang_en"));
            rows.add(row1);
            markup.setKeyboard(rows);

            sendMsg(chatId, text_msg, markup);
            userStates.put(chatId, STATE_SELECTING_LANGUAGE);
            return;
        }

        // НАСТРОЙКИ
        if (text.equals("⚙️ Настройки") || text.equals("⚙️ Settings") || text.equals("/settings")) {
            showSettings(chatId, lang, user);
            return;
        }

        if (reminders.handleCommand(chatId, text, lang)) return;

        // УТРЕННЯЯ СВОДКА
        if (text.equals("/digest") || text.startsWith("/digest ")) {
            logCommandUsage("/digest", chatId);
            handleDigest(chatId, text.substring("/digest".length()).trim().toLowerCase(), user, lang);
            return;
        }

        // ДОМАШНИЙ ГОРОД
        if (text.startsWith("/home ")) {
            String cityName = text.substring("/home ".length()).trim().toLowerCase();
            if (cityService.findCity(cityName) != null) {
                askHomeTimezone(chatId, cityName, lang);
            } else {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ City not found." :
                    "❌ Город не найден.");
            }
            return;
        }

        if (text.equals("/home")) {
            logCommandUsage("/home", chatId);
            String homeCity = userService.getHomeCity(chatId);
            if (homeCity != null) {
                City city = cityService.homeCity(user);
                if (city != null) {
                    String displayName = cityService.getCityNameLocalized(city, lang);
                    String countryName = cityService.getCountryLocalized(city, lang);
                    java.time.ZonedDateTime cityTime = java.time.ZonedDateTime.now(java.time.ZoneId.of(city.getTimezone()));
                    String timePattern = "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm";
                    String timeStr = cityTime.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, "en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru")));
                    int offsetSeconds = cityTime.getOffset().getTotalSeconds();
                    int offsetHours = offsetSeconds / 3600;
                    String utcStr = String.format("UTC%s%02d", offsetHours >= 0 ? "+" : "-", Math.abs(offsetHours));

                    StringBuilder sb = new StringBuilder();
                    sb.append("🏠 <b>").append("en".equals(lang) ? "Your Home City" : "Ваш домашний город").append("</b>\n\n");
                    sb.append("🌍 <b>").append(displayName).append("</b>\n");
                    if (countryName != null && !countryName.isEmpty()) sb.append("   📍 ").append(countryName).append("\n");
                    sb.append("   🕐 ").append(timeStr).append(" | 🌐 ").append(utcStr).append("\n\n");
                    sb.append("en".equals(lang) ? "Use /home city to change it." : "Используйте /home город чтобы изменить.");
                    sendMsg(chatId, sb.toString());
                }
            } else {
                sendMsg(chatId, "en".equals(lang) ?
                    "🏠 You haven't set a home city yet.\n\nUse /home Moscow to set it." :
                    "🏠 Вы еще не задали домашний город.\n\nИспользуйте /home Москва чтобы задать.");
            }
            return;
        }

        // МИРОВЫЕ ЧАСЫ
        if (text.equals("/worldclock")) {
            logCommandUsage("/worldclock", chatId);
            String[] worldCities = {"moscow", "london", "new york", "tokyo", "dubai", "sydney", "los angeles", "beijing"};

            StringBuilder sb = new StringBuilder();
            sb.append("🌍 <b>").append("en".equals(lang) ? "World Clock" : "Мировые часы").append("</b>\n\n");

            for (String cityName : worldCities) {
                City city = cityService.findCity(cityName);
                if (city != null) {
                    java.time.ZonedDateTime cityTime = java.time.ZonedDateTime.now(java.time.ZoneId.of(city.getTimezone()));
                    String timePattern = "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm";
                    String timeStr = cityTime.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, "en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru")));
                    String displayName = cityService.getCityNameLocalized(city, lang);

                    int offsetSeconds = cityTime.getOffset().getTotalSeconds();
                    int offsetHours = offsetSeconds / 3600;
                    String utcStr = String.format("UTC%s%02d", offsetHours >= 0 ? "+" : "-", Math.abs(offsetHours));

                    sb.append("🕐 <b>").append(displayName).append("</b>: ").append(timeStr).append(" (").append(utcStr).append(")\n");
                }
            }

            sendMsg(chatId, sb.toString());
            return;
        }

        // КОНВЕРТЕР ВРЕМЕНИ
        if (text.startsWith("/convert ")) {
            String homeCity = userService.getHomeCity(chatId);
            if (homeCity == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ You haven't set a home city. Use /home city to set it." :
                    "❌ Вы не задали домашний город. Используйте /home город чтобы задать.");
                return;
            }

            City city1 = cityService.homeCity(user);
            if (city1 == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Home city not found in database." :
                    "❌ Домашний город не найден в базе данных.");
                return;
            }

            String args = text.substring("/convert ".length()).trim();
            String[] parts = args.split("\\s+");

            if (parts.length < 2) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Format: /convert Tokyo 15:00" :
                    "❌ Формат: /convert Токио 15:00");
                return;
            }

            // Последний элемент - время
            String timeStr = parts[parts.length - 1];
            if (!timeStr.matches("\\d{1,2}:\\d{2}")) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Invalid time format. Use HH:MM (e.g., 15:00)." :
                    "❌ Неверный формат времени. Используйте ЧЧ:ММ (например, 15:00).");
                return;
            }

            // Собираем строку города (все кроме последнего элемента)
            StringBuilder cityBuilder = new StringBuilder();
            for (int i = 0; i < parts.length - 1; i++) {
                if (i > 0) cityBuilder.append(" ");
                cityBuilder.append(parts[i]);
            }
            String cityStr = cityBuilder.toString().toLowerCase().trim();

            City city2 = cityService.findCity(cityStr);
            if (city2 == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ City not found." :
                    "❌ Город не найден.");
                return;
            }

            // Конвертируем время
            java.time.ZoneId zone1 = java.time.ZoneId.of(city1.getTimezone());
            java.time.ZoneId zone2 = java.time.ZoneId.of(city2.getTimezone());

            String[] timeParts = timeStr.split(":");
            int hours = Integer.parseInt(timeParts[0]);
            int minutes = Integer.parseInt(timeParts[1]);

            java.time.ZonedDateTime timeInCity1 = java.time.ZonedDateTime.of(java.time.LocalDate.now(), java.time.LocalTime.of(hours, minutes), zone1);
            java.time.ZonedDateTime timeInCity2 = timeInCity1.withZoneSameInstant(zone2);

            String timePattern = "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm";
            String convertedTimeStr = timeInCity2.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, "en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru")));

            String displayName1 = cityService.getCityNameLocalized(city1, lang);
            String displayName2 = cityService.getCityNameLocalized(city2, lang);

            sendMsg(chatId, "en".equals(lang) ?
                "🕐 <b>" + timeStr + "</b> in " + displayName1 + " = <b>" + convertedTimeStr + "</b> in " + displayName2 :
                "🕐 <b>" + timeStr + "</b> в " + displayName1 + " = <b>" + convertedTimeStr + "</b> в " + displayName2);
            return;
        }

        // РАЗНИЦА ВО ВРЕМЕНИ
        if (text.startsWith("/diff ")) {
            String args = text.substring("/diff ".length()).trim().toLowerCase();

            City city1 = null;
            City city2 = null;

            for (int i = 1; i < args.length(); i++) {
                String part1 = args.substring(0, i).trim();
                String part2 = args.substring(i).trim();
                City c1 = cityService.findCity(part1);
                if (c1 != null) {
                    City c2 = cityService.findCity(part2);
                    if (c2 != null) {
                        city1 = c1;
                        city2 = c2;
                        break;
                    }
                }
            }

            if (city1 == null || city2 == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Cities not found. Format: /diff Moscow New York" :
                    "❌ Города не найдены. Формат: /diff Москва Нью-Йорк");
                return;
            }

            java.time.ZoneId zone1 = java.time.ZoneId.of(city1.getTimezone());
            java.time.ZoneId zone2 = java.time.ZoneId.of(city2.getTimezone());

            java.time.ZonedDateTime now1 = java.time.ZonedDateTime.now(zone1);
            int offset1 = zone1.getRules().getOffset(now1.toInstant()).getTotalSeconds();
            int offset2 = zone2.getRules().getOffset(now1.toInstant()).getTotalSeconds();
            double diffHours = (offset2 - offset1) / 3600.0;

            String displayName1 = cityService.getCityNameLocalized(city1, lang);
            String displayName2 = cityService.getCityNameLocalized(city2, lang);

            String diffStr = (diffHours >= 0 ? "+" : "") + java.math.BigDecimal.valueOf(diffHours).stripTrailingZeros().toPlainString();

            sendMsg(chatId, "en".equals(lang) ?
                "🕐 Time difference between <b>" + displayName1 + "</b> and <b>" + displayName2 + "</b>: " + diffStr + " hours" :
                "🕐 Разница между <b>" + displayName1 + "</b> и <b>" + displayName2 + "</b>: " + diffStr + " часов");
            return;
        }

        if (text.equals("/help") || text.equals("📖 Помощь") || text.equals("📖 Help")) {
            String helpText = BotTexts.help(lang, botUsername);
            sendMsg(chatId, helpText);
            return;
        }

        if (admin.handleCommands(chatId, text, user, lang)) return;

        if (text.equals("/download") || text.equals("📥 Скачать") || text.equals("📥 Download")) { showDownloadMenu(chatId, lang); return; }
        if (text.equals("/lang") || text.equals("🌐 Язык") || text.equals("🌐 Language")) {
            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<InlineKeyboardButton> row = new ArrayList<>();
            row.add(createInlineButton("🇷🇺 Русский", "lang_ru"));
            row.add(createInlineButton("🇬🇧 English", "lang_en"));
            rows.add(row);
            markup.setKeyboard(rows);
            sendMsg(chatId, "🌍 Выберите язык / Choose language:", markup);
            return;
        }
        if (text.equals("/search_city") || text.equals("🔍 Поиск") || text.equals("🔍 Search")) {
            logCommandUsage("/search_city", chatId);
            userStates.put(chatId, STATE_WAITING_CITY);
            sendMsg(chatId, "en".equals(lang) ? "🔍 Enter city name:" : "🔍 Введите название города:");
            return;
        }
                if (text.equals("/view_favorites") || text.equals("⭐ Избранное") || text.equals("⭐ Favorites")) {
            logCommandUsage("/view_favorites", chatId);
            try {
                List<String> favs = userService.getFavorites(chatId);
                List<CustomCity> customCities = customCityService.getUserCustomCities(chatId);

                if ((favs == null || favs.isEmpty()) && (customCities == null || customCities.isEmpty())) {
                    sendMsg(chatId, "en".equals(lang) ? "⭐ Your favorites list is empty.\n\nUse /search_city to find cities and add them!" : "⭐ Ваш список избранных городов пуст.\n\nИспользуйте /search_city чтобы найти города и добавить их!");
                } else {
                    StringBuilder sb = new StringBuilder();

                    if (favs != null && !favs.isEmpty()) {
                        sb.append("en".equals(lang) ? "⭐ <b>Your Favorites:</b>\n\n" : "⭐ <b>Ваше избранное:</b>\n\n");
                        for (String cityName : favs) {
                            City city = cityService.findCity(cityName);
                            if (city != null) {
                                String displayName = cityService.getCityNameLocalized(city, lang);
                                String countryName = cityService.getCountryLocalized(city, lang);
                                java.time.ZonedDateTime cityTime = java.time.ZonedDateTime.now(java.time.ZoneId.of(city.getTimezone()));
                                String timeFormat = user.getTimeFormat();
                                String timeStr = "12".equals(timeFormat) ?
                                    cityTime.format(java.time.format.DateTimeFormatter.ofPattern("hh:mm a")) :
                                    cityTime.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
                                int offsetSeconds = cityTime.getOffset().getTotalSeconds();
                                int offsetHours = offsetSeconds / 3600;
                                String utcStr = String.format("UTC%s%02d", offsetHours >= 0 ? "+" : "-", Math.abs(offsetHours));
                                sb.append("🌍 <b>").append(displayName).append("</b>\n")
                                  .append("   📍 ").append(countryName).append("\n")
                                  .append("   🕐 ").append(timeStr).append(" | 🌐 ").append(utcStr).append("\n\n");
                            }
                        }
                    }

                    if (customCities != null && !customCities.isEmpty()) {
                        sb.append("🏙️ <b>").append("en".equals(lang) ? "Custom Cities:" : "Пользовательские города:").append("</b>\n\n");
                        for (CustomCity cc : customCities) {
                            ZonedDateTime now = customCityService.getTimeForCustomCity(cc);
                            String timeFormat = user.getTimeFormat();
                            String timeStr = "12".equals(timeFormat) ?
                                now.format(DateTimeFormatter.ofPattern("hh:mm a")) :
                                now.format(DateTimeFormatter.ofPattern("HH:mm"));
                            String displayName = cc.getName().substring(0, 1).toUpperCase() + cc.getName().substring(1);
                            sb.append("🏙️ <b>").append(displayName).append("</b>\n")
                              .append("   🌐 UTC").append(cc.getTimezone()).append("\n")
                              .append("   🕐 ").append(timeStr).append("\n\n");
                        }
                    }

                    InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                    InlineKeyboardButton removeBtn = new InlineKeyboardButton();
                    removeBtn.setText("en".equals(lang) ? "🗑️ Remove city" : "🗑️ Удалить город");
                    removeBtn.setCallbackData("remove_fav:start");
                    List<List<InlineKeyboardButton>> rows = new ArrayList<>();
                    List<InlineKeyboardButton> row = new ArrayList<>();
                    row.add(removeBtn);
                    rows.add(row);
                    markup.setKeyboard(rows);

                    sendMsg(chatId, sb.toString(), markup);
                }
            } catch (Exception e) {
                log.error("Favorites error: {}", e.getMessage(), e);
                sendMsg(chatId, "❌ Error loading favorites: " + e.getMessage());
            }
            return;
        }
                if (text.equals("/create_custom")) {
            logCommandUsage("/create_custom", chatId);
            userStates.put(chatId, STATE_WAITING_CUSTOM_CITY_NAME);
            sendMsg(chatId, "en".equals(lang) ?
                "🏙️ Enter the name of your custom city:" :
                "🏙️ Введите название вашего пользовательского города:");
            return;
        }

        if (text.equals("/list_custom")) {
            List<CustomCity> customCities = customCityService.getUserCustomCities(chatId);
            if (customCities.isEmpty()) {
                sendMsg(chatId, "en".equals(lang) ?
                    "🏙️ You have no custom cities." :
                    "🏙️ У вас нет пользовательских городов.");
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append("en".equals(lang) ? "🏙️ <b>Your Custom Cities:</b>\n\n" : "🏙️ <b>Ваши пользовательские города:</b>\n\n");
                for (CustomCity cc : customCities) {
                    ZonedDateTime now = customCityService.getTimeForCustomCity(cc);
                    String timeStr = now.format(DateTimeFormatter.ofPattern("HH:mm"));
                    String displayName = cc.getName().substring(0, 1).toUpperCase() + cc.getName().substring(1);
                    sb.append("🏙️ <b>").append(displayName).append("</b>\n")
                      .append("   🌐 UTC").append(cc.getTimezone()).append("\n")
                      .append("   🕐 ").append(timeStr).append("\n\n");
                }
                sendMsg(chatId, sb.toString());
            }
            return;
        }

        if (text.startsWith("/change_UTC_custom ")) {
            String cityName = text.substring("/change_UTC_custom ".length()).toLowerCase().trim();
            CustomCity customCity = customCityService.findCustomCityByNameAndUserId(chatId, cityName);
            if (customCity != null) {
                userStates.put(chatId, STATE_WAITING_CHANGE_UTC_CUSTOM + ":" + cityName);
                sendMsg(chatId, "en".equals(lang) ?
                    "🕐 Enter new timezone in format +07 or -11:" :
                    "🕐 Введите новый часовой пояс в формате +07 или -11:");
            } else {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Custom city not found." :
                    "❌ Пользовательский город не найден.");
            }
            return;
        }

        if (text.startsWith("/change_name_custom ")) {
            String cityName = text.substring("/change_name_custom ".length()).toLowerCase().trim();
            CustomCity customCity = customCityService.findCustomCityByNameAndUserId(chatId, cityName);
            if (customCity != null) {
                userStates.put(chatId, STATE_WAITING_CHANGE_NAME_CUSTOM + ":" + cityName);
                sendMsg(chatId, "en".equals(lang) ?
                    "✏️ Enter new city name:" :
                    "✏️ Введите новое название города:");
            } else {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Custom city not found." :
                    "❌ Пользовательский город не найден.");
            }
            return;
        }

        if (text.equals("/delete_custom")) {
            List<CustomCity> customCities = customCityService.getUserCustomCities(chatId);
            if (customCities.isEmpty()) {
                sendMsg(chatId, "en".equals(lang) ?
                    "🏙️ You have no custom cities to delete." :
                    "🏙️ У вас нет пользовательских городов для удаления.");
                return;
            }
            userStates.put(chatId, STATE_WAITING_DELETE_CUSTOM_CITY);
            StringBuilder sb = new StringBuilder();
            sb.append("en".equals(lang) ? "🗑️ <b>Delete Custom City</b>\n\nYour custom cities:\n" : "🗑️ <b>Удалить пользовательский город</b>\n\nВаши пользовательские города:\n");
            for (CustomCity cc : customCities) {
                String displayName = cc.getName().substring(0, 1).toUpperCase() + cc.getName().substring(1);
                sb.append("• ").append(displayName).append("\n");
            }
            sb.append("\n").append("en".equals(lang) ? "Enter the name of the city to delete:" : "Введите название города для удаления:");
            sendMsg(chatId, sb.toString());
            return;
        }
        if (support.handleDialog(chatId, text, user, lang)) return;

        if (admin.handlePanel(chatId, text, user, lang)) return;

        // ========== КОМАНДА /mystats (статистика пользователя) ==========
        boolean isStaff = user.getRole() == User.Role.ADMIN || user.getRole() == User.Role.OWNER
            || chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID;
        if (text.equals("/mystats") || (text.equals("/stats") && !isStaff)) {
            try {
                int favCount = userService.getFavorites(chatId).size();
                int customCount = customCityService.getUserCustomCities(chatId).size();
                int reminderCount = reminderService.list(chatId).size();
                List<SupportMessage> tickets = supportService.getUserMessages(chatId);

                String body = "en".equals(lang) ?
                    "📊 <b>YOUR STATISTICS</b>\n\n" +
                    "⭐ Favorite cities: <b>" + favCount + "</b>\n" +
                    "🏙️ Custom cities: <b>" + customCount + "</b>\n" +
                    "⏰ Active reminders: <b>" + reminderCount + "</b>\n" +
                    "💬 Support tickets: <b>" + tickets.size() + "</b>\n" +
                    "🌐 Language: <b>" + user.getLanguage().toUpperCase() + "</b>\n" +
                    "🕐 Time format: <b>" + user.getTimeFormat() + "-hour</b>\n" +
                    (user.getHomeCity() != null ? "🏠 Home city: <b>" + user.getHomeCity() + "</b>" : "") :
                    "📊 <b>ВАША СТАТИСТИКА</b>\n\n" +
                    "⭐ Избранных городов: <b>" + favCount + "</b>\n" +
                    "🏙️ Своих городов: <b>" + customCount + "</b>\n" +
                    "⏰ Активных напоминаний: <b>" + reminderCount + "</b>\n" +
                    "💬 Обращений в поддержку: <b>" + tickets.size() + "</b>\n" +
                    "🌐 Язык: <b>" + user.getLanguage().toUpperCase() + "</b>\n" +
                    "🕐 Формат времени: <b>" + user.getTimeFormat() + "-часовой</b>\n" +
                    (user.getHomeCity() != null ? "🏠 Домашний город: <b>" + user.getHomeCity() + "</b>" : "");

                sendMsg(chatId, body);
            } catch (Exception e) {
                sendMsg(chatId, "❌ " + e.getMessage());
            }
            return;
        }

        // ========== КОМАНДА /stats ==========
        // ========== КОМАНДА /weather ==========
        // ========== ЭКСПОРТ/ИМПОРТ ИЗБРАННОГО ==========
        if (text.equals("/export_favorites")) {
            String currentUsername = user != null ? user.getUsername() : null;
            if (!featureFlagService.isNewVersion(chatId, currentUsername)) {
                sendMsg(chatId, "en".equals(lang) ? "🧪 This command is in beta." : "🧪 Эта команда в бета-тестировании.");
                return;
            }
            List<String> favorites = userService.getFavorites(chatId);
            if (favorites.isEmpty()) {
                sendMsg(chatId, "en".equals(lang) ? "⭐ No favorites to export." : "⭐ Нет избранных городов для экспорта.");
                return;
            }

            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            String json;
            try {
                json = mapper.writeValueAsString(favorites);
            } catch (Exception e) {
                sendMsg(chatId, "❌ Error exporting favorites.");
                return;
            }

            sendMsg(chatId, "📤 <b>" + ("en".equals(lang) ? "Your favorites:" : "Ваши избранные:") + "</b>\n\n<code>" + json + "</code>\n\n" +
                ("en".equals(lang) ? "Save this code to restore later with /import_favorites" : "Сохраните этот код для восстановления через /import_favorites"));
            return;
        }

        if (text.startsWith("/import_favorites ")) {
            String json = text.substring(18).trim();
            try {
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                List<String> favorites = mapper.readValue(json, mapper.getTypeFactory().constructCollectionType(List.class, String.class));

                int count = 0;
                for (String city : favorites) {
                    if (cityService.findCity(city) != null) {
                        userService.addFavorite(chatId, city);
                        count++;
                    }
                }

                sendMsg(chatId, "✅ " + ("en".equals(lang) ? "Imported " + count + " cities" : "Импортировано " + count + " городов"));
            } catch (Exception e) {
                sendMsg(chatId, "❌ " + ("en".equals(lang) ? "Invalid format" : "Неверный формат"));
            }
            return;
        }


        if (text.startsWith("/weather ")) {
            String currentUsername = user != null ? user.getUsername() : null;
            if (!featureFlagService.isNewVersion(chatId, currentUsername)) {
                sendMsg(chatId, "en".equals(lang) ? "🧪 This command is in beta. Use /join_beta to access it." : "🧪 Эта команда в бета-тестировании. Используйте /join_beta для доступа.");
                return;
            }
            String cityName = text.substring(9).trim();
            City city = cityService.findCity(cityName);
            if (city == null) {
                List<City> found = cityService.searchCitiesFuzzy(cityName);
                if (!found.isEmpty()) city = found.get(0);
            }
            if (city != null) {
                sendMsg(chatId, cityService.getWeatherOnly(city, lang));
            } else {
                sendMsg(chatId, "en".equals(lang) ? "❌ City not found." : "❌ Город не найден.");
            }
            return;
        }

        // ========== КОМАНДА /compare ==========
        if (text.startsWith("/compare ")) {
            String currentUsername = user != null ? user.getUsername() : null;
            if (!featureFlagService.isNewVersion(chatId, currentUsername)) {
                sendMsg(chatId, "en".equals(lang) ? "🧪 This command is in beta. Use /join_beta to access it." : "🧪 Эта команда в бета-тестировании. Используйте /join_beta для доступа.");
                return;
            }
            String[] parts = text.substring(9).trim().split("\\s+");
            if (parts.length < 2) {
                sendMsg(chatId, "en".equals(lang) ? "Usage: /compare City1 City2" : "Использование: /compare Город1 Город2");
                return;
            }
            City city1 = cityService.findCity(parts[0]);
            City city2 = cityService.findCity(parts[1]);
            if (city1 == null || city2 == null) {
                sendMsg(chatId, "en".equals(lang) ? "❌ One or both cities not found." : "❌ Один или оба города не найдены.");
                return;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("📊 <b>").append("en".equals(lang) ? "COMPARISON" : "СРАВНЕНИЕ").append("</b>\\n\\n");
            java.time.ZoneId z1 = java.time.ZoneId.of(city1.getTimezone());
            java.time.ZoneId z2 = java.time.ZoneId.of(city2.getTimezone());
            java.time.ZonedDateTime t1 = java.time.ZonedDateTime.now(z1);
            java.time.ZonedDateTime t2 = java.time.ZonedDateTime.now(z2);
            long diffMinutes = (t1.getOffset().getTotalSeconds() - t2.getOffset().getTotalSeconds()) / 60;
            String n1 = cityService.getCityNameLocalized(city1, lang);
            String n2 = cityService.getCityNameLocalized(city2, lang);
            String tf = user.getTimeFormat();
            String tp = "12".equals(tf) ? "hh:mm a" : "HH:mm";
            sb.append("🏙️ ").append(n1).append(": ").append(t1.format(java.time.format.DateTimeFormatter.ofPattern(tp))).append("\\n");
            sb.append("🏙️ ").append(n2).append(": ").append(t2.format(java.time.format.DateTimeFormatter.ofPattern(tp))).append("\\n\\n");
            sb.append("⏱️ ").append("en".equals(lang) ? "Time difference: " : "Разница во времени: ");
            long hours = Math.abs(diffMinutes) / 60;
            long mins = Math.abs(diffMinutes) % 60;
            sb.append(hours).append("h ").append(mins).append("m");
            sendMsg(chatId, sb.toString());
            return;
        }

        // ========== УПРАВЛЕНИЕ ВЕРСИЯМИ ==========
        if (text.equals("/enable_new_version") && chatId == 1319065617L) {
            featureFlagService.enableForAll();
            sendMsg(chatId, "✅ Новая версия включена для ВСЕХ пользователей!");
            return;
        }
        if (text.equals("/disable_new_version") && chatId == 1319065617L) {
            featureFlagService.disableForAll();
            sendMsg(chatId, "❌ Новая версия выключена для всех. Только бета-тестеры.");
            return;
        }
        if (text.equals("/beta_status") && chatId == 1319065617L) {
            String status = featureFlagService.isGlobalEnabled() ? "🟢 ВКЛЮЧЕНА ДЛЯ ВСЕХ" : "🔴 ТОЛЬКО БЕТА";
            sendMsg(chatId, "📊 Статус версии:\\n" + status + "\\n👥 Бета-тестеров: " + featureFlagService.getBetaCount());
            return;
        }
        if (text.equals("/join_beta")) {
            featureFlagService.addBetaUser(chatId);
            sendMsg(chatId, "en".equals(lang) ?
                "✅ You joined beta testing! New features are now available." :
                "✅ Вы присоединились к бета-тестированию! Новые функции доступны.");
            return;
        }
        if (text.equals("/leave_beta")) {
            featureFlagService.removeBetaUser(chatId);
            sendMsg(chatId, "en".equals(lang) ?
                "✅ You left beta testing." :
                "✅ Вы вышли из бета-тестирования.");
            return;
        }


        if (admin.handleStats(chatId, text, user, lang)) return;

        if (text.equals("🏙️ Пользовательский город") || text.equals("🏙️ Custom City")) {
            String desc = "en".equals(lang) ?
                "🏙️ <b>Custom City</b>\n\nA custom city is a city that is not in our database.\n\nYou can create your own city by specifying:\n• Name (must be unique)\n• Timezone (e.g., +07 or -11)\n\nTo create a custom city, use the button below:" :
                "🏙️ <b>Пользовательский город</b>\n\nПользовательский город — это город, которого нет в нашей базе.\n\nВы можете создать свой город, указав:\n• Название (должно быть уникальным)\n• Часовой пояс (например, +07 или -11)\n\nЧтобы создать пользовательский город, используйте кнопку ниже:";

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            InlineKeyboardButton btn = new InlineKeyboardButton();
            btn.setText("en".equals(lang) ? "➕ Create Custom City" : "➕ Создать пользовательский город");
            btn.setCallbackData("create_custom_city");
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<InlineKeyboardButton> row = new ArrayList<>();
            row.add(btn);
            rows.add(row);
            markup.setKeyboard(rows);
            sendMsg(chatId, desc, markup);
            return;
        }
        if (text.equals("/cancel") || text.equals("❌ Отмена") || text.equals("❌ Cancel")) {
            userStates.remove(chatId);
            sendMsg(chatId, "en".equals(lang) ? "✅ Action cancelled." : "✅ Действие отменено.");
            return;
        }

        String state = userStates.get(chatId);
        if (state != null) {
            if (state.equals(STATE_WAITING_CUSTOM_CITY_NAME)) {
                userStates.remove(chatId);
                String cityName = text.toLowerCase().trim();

                // Проверяем обычные города
                City existingCity = cityService.findCity(cityName);
                if (existingCity != null) {
                    String msg = "en".equals(lang) ?
                        "❌ The name is already taken. Perhaps you were looking for this city:" :
                        "❌ Название занято. Возможно, вы искали этот город:";
                    sendMsg(chatId, msg);
                    sendCityCard(chatId, cityService.getCityInfo(existingCity, lang, user.getTimeFormat()), existingCity.getName(), lang);
                    return;
                }

                // Проверяем лимит 3 города
                if (!customCityService.canCreateMoreCities(chatId)) {
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ You can only create up to 3 custom cities." :
                        "❌ Вы можете создать максимум 3 пользовательских города.");
                    return;
                }

                // Проверяем пользовательские города ЭТОГО пользователя
                if (customCityService.isNameTakenByUser(chatId, cityName)) {
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ You already have a custom city with this name." :
                        "❌ У вас уже есть пользовательский город с таким названием.");
                    return;
                }

                userStates.put(chatId, "CUSTOM_CITY_NAME:" + cityName);
                sendMsg(chatId, "en".equals(lang) ?
                    "✅ Name is available!\n\nNow enter the timezone in format:\n<code>+07</code> or <code>-11</code>" :
                    "✅ Название свободно!\n\nТеперь введите часовой пояс в формате:\n<code>+07</code> или <code>-11</code>");
                return;
            }

            if (state.startsWith("CUSTOM_CITY_NAME:")) {
                String cityName = state.substring("CUSTOM_CITY_NAME:".length());
                String timezone = text.trim();

                if (!timezone.matches("[+-]\\d{1,2}")) {
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ Invalid timezone format. Use +07 or -11" :
                        "❌ Неверный формат часового пояса. Используйте +07 или -11");
                    return;
                }

                int hours = Integer.parseInt(timezone.replace("+", "").replace("-", ""));
                if (timezone.startsWith("-")) hours = -hours;
                if (hours > 12 || hours < -12) {
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ Timezone must be between -12 and +12" :
                        "❌ Часовой пояс должен быть между -12 и +12");
                    return;
                }

                CustomCity customCity = customCityService.createCustomCity(chatId, cityName, timezone);
                userStates.remove(chatId);

                String msg = "en".equals(lang) ?
                    "✅ Custom city <b>" + cityName + "</b> created successfully!\n\n🌐 Timezone: UTC" + timezone :
                    "✅ Пользовательский город <b>" + cityName + "</b> успешно создан!\n\n🌐 Часовой пояс: UTC" + timezone;
                sendMsg(chatId, msg);
                sendMsg(chatId, customCityService.getCustomCityInfo(customCity, lang, user.getTimeFormat()));
                return;
            }
                        if (state.equals(STATE_WAITING_DELETE_CUSTOM_CITY)) {
                userStates.remove(chatId);
                String cityName = text.toLowerCase().trim();
                List<CustomCity> customCities = customCityService.getUserCustomCities(chatId);
                CustomCity cityToDelete = null;
                for (CustomCity cc : customCities) {
                    if (cc.getName().equalsIgnoreCase(cityName)) {
                        cityToDelete = cc;
                        break;
                    }
                }
                if (cityToDelete != null) {
                    customCityService.deleteCustomCity(cityToDelete);
                    sendMsg(chatId, "en".equals(lang) ?
                        "✅ Custom city deleted successfully!" :
                        "✅ Пользовательский город успешно удалён!");
                } else {
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ Custom city not found in your list." :
                        "❌ Пользовательский город не найден в вашем списке.");
                }
                return;
            }
            if (state.startsWith(STATE_WAITING_CHANGE_UTC_CUSTOM + ":")) {
                String cityName = state.substring((STATE_WAITING_CHANGE_UTC_CUSTOM + ":").length());
                CustomCity customCity = customCityService.findCustomCityByNameAndUserId(chatId, cityName);
                if (customCity != null) {
                    String newTz = text.trim();
                    if (!newTz.matches("[+-]\\d{1,2}")) {
                        sendMsg(chatId, "en".equals(lang) ?
                            "❌ Invalid timezone format. Use +07 or -11" :
                            "❌ Неверный формат часового пояса. Используйте +07 или -11");
                        userStates.remove(chatId);
                        return;
                    }

                    int hours = Integer.parseInt(newTz.replace("+", "").replace("-", ""));
                    if (newTz.startsWith("-")) hours = -hours;
                    if (hours > 12 || hours < -12) {
                        sendMsg(chatId, "en".equals(lang) ?
                            "❌ Timezone must be between -12 and +12" :
                            "❌ Часовой пояс должен быть между -12 и +12");
                        userStates.remove(chatId);
                        return;
                    }

                    customCity.setTimezone(newTz);
                    customCityService.updateCustomCity(customCity);
                    String displayName = customCity.getName().substring(0, 1).toUpperCase() + customCity.getName().substring(1);
                    sendMsg(chatId, "en".equals(lang) ?
                        "✅ Timezone for <b>" + displayName + "</b> updated to UTC" + newTz :
                        "✅ Часовой пояс для <b>" + displayName + "</b> обновлён на UTC" + newTz);
                }
                userStates.remove(chatId);
                return;
            }

            if (state.startsWith(STATE_WAITING_HOME_TZ + ":")) {
                String cityName = state.substring((STATE_WAITING_HOME_TZ + ":").length());
                String timezone = text.trim();
                if (timezone.startsWith("/")) {
                    userStates.remove(chatId);
                } else if (com.worldatlas.bot.service.TimeZones.parse(timezone) == null) {
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ I don't understand this timezone. Examples: UTC+7, +05:30, Asia/Novosibirsk" :
                        "❌ Не понимаю такой часовой пояс. Примеры: UTC+7, +05:30, Asia/Novosibirsk");
                } else {
                    userStates.remove(chatId);
                    userService.setHomeCity(chatId, cityName, timezone);
                    digestService.changeZone(chatId, com.worldatlas.bot.service.TimeZones.parse(timezone));
                    String shown = cityName.substring(0, 1).toUpperCase() + cityName.substring(1);
                    sendMsg(chatId, "en".equals(lang) ?
                        "✅ Home city: <b>" + shown + "</b>, " + timezone :
                        "✅ Домашний город: <b>" + shown + "</b>, " + timezone);
                }
                return;
            }

            if (state.equals(STATE_WAITING_HOME_CITY)) {
                userStates.remove(chatId);
                String cityName = text.toLowerCase().trim();
                City city = cityService.findCity(cityName);
                if (city != null) {
                    askHomeTimezone(chatId, cityName, lang);
                } else {
                    InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                    List<List<InlineKeyboardButton>> rows = new ArrayList<>();
                    List<InlineKeyboardButton> row = new ArrayList<>();
                    row.add(createInlineButton("en".equals(lang) ? "❌ Cancel" : "❌ Отмена", "cancel_home_city"));
                    rows.add(row);
                    markup.setKeyboard(rows);
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ This city is not in the database. Please enter another city." :
                        "❌ Данного города нет в базе данных. Введите другой город.", markup);
                    userStates.put(chatId, STATE_WAITING_HOME_CITY);
                }
                return;
            }

            if (state.startsWith(STATE_WAITING_CHANGE_NAME_CUSTOM + ":")) {
                String cityName = state.substring((STATE_WAITING_CHANGE_NAME_CUSTOM + ":").length());
                CustomCity customCity = customCityService.findCustomCityByNameAndUserId(chatId, cityName);
                if (customCity != null) {
                    String newName = text.toLowerCase().trim();
                    String oldName = customCity.getName();
                    customCity.setName(newName);
                    customCityService.updateCustomCity(customCity);
                    String displayName = newName.substring(0, 1).toUpperCase() + newName.substring(1);
                    sendMsg(chatId, "en".equals(lang) ?
                        "✅ City renamed from <b>" + oldName + "</b> to <b>" + displayName + "</b>" :
                        "✅ Город переименован из <b>" + oldName + "</b> в <b>" + displayName + "</b>");
                }
                userStates.remove(chatId);
                return;
            }

            if (reminders.handleState(chatId, text, state, user, lang)) return;


            if (state.equals(STATE_WAITING_CITY)) {
                userStates.remove(chatId);

        City city = cityService.findCity(text);
                if (city != null) {
                    sendCityCard(chatId, cityService.getCityInfoWithWeather(city, lang, user.getTimeFormat(), user), city.getName(), lang);
                } else {
                    sendMsg(chatId, "en".equals(lang) ? "❌ City not found." : "❌ Город не найден.");
                }
                return; // ВАЖНО: прерываем выполнение, чтобы не дойти до общего обработчика
            } else if (state.equals(STATE_WAITING_REMOVE)) {
                userStates.remove(chatId);
                String cityToRemove = text.toLowerCase().trim();

                // Проверяем обычные города
                if (userService.hasFavorite(chatId, cityToRemove)) {
                    userService.removeFavorite(chatId, cityToRemove);
                    sendMsg(chatId, "en".equals(lang) ? "✅ City removed from favorites." : "✅ Город удален из избранных.");
                    return;
                }

                // Проверяем пользовательские города
                List<CustomCity> customCities = customCityService.getUserCustomCities(chatId);
                CustomCity customCityToRemove = null;
                for (CustomCity cc : customCities) {
                    if (cc.getName().equalsIgnoreCase(cityToRemove)) {
                        customCityToRemove = cc;
                        break;
                    }
                }

                if (customCityToRemove != null) {
                    customCityService.deleteCustomCity(customCityToRemove);
                    String displayName = cityToRemove.substring(0, 1).toUpperCase() + cityToRemove.substring(1);
                    sendMsg(chatId, "en".equals(lang) ?
                        "✅ Custom city <b>" + displayName + "</b> deleted." :
                        "✅ Пользовательский город <b>" + displayName + "</b> удалён.");
                } else {
                    sendMsg(chatId, "en".equals(lang) ?
                        "❌ City not found in favorites." :
                        "❌ Город не найден в избранном.");
                }
            } else if (state.equals(STATE_WAITING_BROADCAST)) {
                userStates.remove(chatId);
                if (user.getRole() == User.Role.ADMIN || user.getRole() == User.Role.OWNER) sendBroadcast(text, lang);
            }
            return;
        }

        // === /download ===
        if (text.equals("/download") || text.equals("📥 Скачать")) {
            String dlText = "en".equals(lang) ?
                "📥 <b>Download WorldTimeMap</b>\n\n" +
                "🤖 Android: https://worldatlas-spring.onrender.com/app/worldatlas.apk\n" +
                "💻 Windows/Mac/Linux: https://worldatlas-spring.onrender.com/app/index.html\n\n" +
                "💡 Or use Mini App directly in Telegram!" :
                "📥 <b>Скачать WorldTimeMap</b>\n\n" +
                "🤖 Android: https://worldatlas-spring.onrender.com/app/worldatlas.apk\n" +
                "💻 Windows/Mac/Linux: https://worldatlas-spring.onrender.com/app/index.html\n\n" +
                "💡 Или используйте Мини-приложение прямо в Telegram!";
            sendMsg(chatId, dlText);
            return;
        }

        // === /users (активные, только для админа) ===
        if (text.equals("/users")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "❌ Доступ запрещён.");
                return;
            }
            List<User> allUsers = userService.getAllUsers();
            StringBuilder sb = new StringBuilder("👥 <b>Активные пользователи:</b>\n\n");
            int active = 0;
            int blocked = 0;
            for (User u : allUsers) {
                boolean isActive = true;
                try {
                    org.telegram.telegrambots.meta.api.methods.send.SendChatAction act =
                        new org.telegram.telegrambots.meta.api.methods.send.SendChatAction();
                    act.setChatId(String.valueOf(u.getChatId()));
                    act.setAction(org.telegram.telegrambots.meta.api.methods.ActionType.TYPING);
                    execute(act);
                } catch (Exception e) {
                    if (e.getMessage() != null && e.getMessage().contains("403")) {
                        isActive = false;
                        blocked++;
                    }
                }
                if (!isActive) continue;
                String display = u.getUsername() != null && !u.getUsername().isEmpty() ? "@" + u.getUsername() :
                    (u.getFirstName() != null && !u.getFirstName().isEmpty() ? u.getFirstName() : "ID:" + u.getChatId());
                sb.append("• ").append(display).append("\n");
                active++;
                if (active >= 50) { sb.append("\n..."); break; }
            }
            sb.append("\n✅ Активных: ").append(active).append(" | ❌ Заблокировали: ").append(blocked);
            sendMsg(chatId, sb.toString());
            return;
        }

        // === /stats (статистика для админа) ===
        if (text.equals("/stats")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "❌ Доступ запрещён.");
                return;
            }
            List<User> allUsers = userService.getAllUsers();
            long withHome = allUsers.stream().filter(u -> u.getHomeCity() != null).count();
            long withFavs = allUsers.stream().filter(u -> u.getFavorites() != null && !u.getFavorites().isEmpty()).count();
            long ruUsers = allUsers.stream().filter(u -> "ru".equals(u.getLanguage())).count();
            long enUsers = allUsers.stream().filter(u -> "en".equals(u.getLanguage())).count();
            String stats = "📊 <b>Статистика бота</b>\n\n" +
                "👥 Всего пользователей: <b>" + allUsers.size() + "</b>\n" +
                "🏠 С домашним городом: <b>" + withHome + "</b>\n" +
                "⭐ С избранным: <b>" + withFavs + "</b>\n" +
                "🇷🇺 Русский: <b>" + ruUsers + "</b>\n" +
                "🇬🇧 English: <b>" + enUsers + "</b>\n\n" +
                "📅 Дата: " + java.time.LocalDate.now();
            sendMsg(chatId, stats);
            return;
        }

        City city = cityService.findCity(text);

        if (city != null) {
            String baseMessage = cityService.getCityInfoWithWeather(city, lang, user.getTimeFormat(), user);

            sendCityCard(chatId, baseMessage, city.getName(), lang);
        } else {
            sendMsg(chatId, "en".equals(lang) ? "❓ Unknown command or city not found. Use /help" : "❓ Неизвестная команда или город не найден. Используйте /help");
        }
    }

    private void handleCallback(Update update) {
        long chatId = update.getCallbackQuery().getMessage().getChatId();
        int messageId = update.getCallbackQuery().getMessage().getMessageId();
        String data = update.getCallbackQuery().getData();
        if (personalData.handleButton(chatId, messageId, data, update.getCallbackQuery().getId(),
                update.getCallbackQuery().getFrom().getLanguageCode())) return;
        User user = userService.getUser(chatId);
        if (user == null) return;
        String lang = user.getLanguage();
        if (terms.handleButton(chatId, messageId, data, user, update.getCallbackQuery().getId())) return;
        // === RATE LIMITING: protect against spam/DDoS ===
        if (!rateLimitService.checkGlobalRateLimit(chatId)) {
            sendMsg(chatId, "en".equals(lang) ?
                "en".equals(lang) ? "⏳ Too many requests. Please wait a minute." : "⏳ Слишком много запросов. Подождите минуту." :
                "⏳ Слишком много запросов. Подождите минуту.");
            return;
        }


        answerCallback(update.getCallbackQuery().getId());

        if (data.equals("lang_ru") || data.equals("start_lang_ru")) {
            userStates.remove(chatId);
            userService.setLanguage(chatId, "ru");
            editMessageText(chatId, messageId, "✅ Язык изменён на Русский!");
            sendWelcome(chatId, "ru");
        } else if (data.equals("lang_en") || data.equals("start_lang_en")) {
            userStates.remove(chatId);
            userService.setLanguage(chatId, "en");
            editMessageText(chatId, messageId, "✅ Language changed to English!");
            sendWelcome(chatId, "en");
        } else if (data.equals("settings_lang")) {
            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<InlineKeyboardButton> row1 = new ArrayList<>();
            row1.add(createInlineButton("🇷🇺 Русский", "settings_lang_ru"));
            row1.add(createInlineButton("🇬🇧 English", "settings_lang_en"));
            rows.add(row1);
            List<InlineKeyboardButton> row2 = new ArrayList<>();
            row2.add(createInlineButton("en".equals(lang) ? "🔙 Back" : "🔙 Назад", "settings_back"));
            rows.add(row2);
            markup.setKeyboard(rows);
            editMessageText(chatId, messageId, "en".equals(lang) ? "🌐 Choose language:" : "🌐 Выберите язык:", markup);
        } else if (data.equals("settings_lang_ru")) {
            userService.setLanguage(chatId, "ru");
            editMessageText(chatId, messageId, "✅ Язык успешно изменен на русский.");
            User updatedUser = userService.getUser(chatId);
            showSettings(chatId, "ru", updatedUser);
            SendMessage msg = new SendMessage();
            msg.setChatId(String.valueOf(chatId));
            msg.setText("🏠 Главное меню:");
            msg.setReplyMarkup(getMainMenuKeyboard("ru"));
            try {
                execute(msg);
            } catch (TelegramApiException e) {
                log.error("Send error: " + e.getMessage());
            }
        } else if (data.equals("settings_lang_en")) {
            userService.setLanguage(chatId, "en");
            editMessageText(chatId, messageId, "✅ Language successfully changed to English.");
            User updatedUser = userService.getUser(chatId);
            showSettings(chatId, "en", updatedUser);
            SendMessage msg = new SendMessage();
            msg.setChatId(String.valueOf(chatId));
            msg.setText("🏠 Main menu:");
            msg.setReplyMarkup(getMainMenuKeyboard("en"));
            try {
                execute(msg);
            } catch (TelegramApiException e) {
                log.error("Send error: " + e.getMessage());
            }
        } else if (data.equals("settings_home")) {
            String homeCity = userService.getHomeCity(chatId);
            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();

            if (homeCity != null) {
                City city = cityService.homeCity(user);
                if (city != null) {
                    String displayName = cityService.getCityNameLocalized(city, lang);
                    String countryName = cityService.getCountryLocalized(city, lang);
                    java.time.ZonedDateTime cityTime = java.time.ZonedDateTime.now(java.time.ZoneId.of(city.getTimezone()));
                    String timePattern = "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm";
                    String timeStr = cityTime.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, "en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru")));
                    int offsetSeconds = cityTime.getOffset().getTotalSeconds();
                    int offsetHours = offsetSeconds / 3600;
                    String utcStr = String.format("UTC%s%02d", offsetHours >= 0 ? "+" : "-", Math.abs(offsetHours));

                    String text = "🏠 <b>" + ("en".equals(lang) ? "Your Home City" : "Ваш домашний город") + "</b>\n\n" +
                        "🌍 <b>" + displayName + "</b>\n" +
                        (countryName == null || countryName.isEmpty() ? "" : "   📍 " + countryName + "\n") +
                        "   🕐 " + timeStr + " | 🌐 " + utcStr;

                    List<InlineKeyboardButton> row1 = new ArrayList<>();
                    row1.add(createInlineButton("en".equals(lang) ? "✏️ Change" : "✏️ Изменить", "settings_home_change"));
                    rows.add(row1);
                    List<InlineKeyboardButton> row2 = new ArrayList<>();
                    row2.add(createInlineButton("🗑️ " + ("en".equals(lang) ? "Delete" : "Удалить"), "settings_home_delete"));
                    rows.add(row2);
                    List<InlineKeyboardButton> row3 = new ArrayList<>();
                    row3.add(createInlineButton("🔙 " + ("en".equals(lang) ? "Back" : "Назад"), "settings_back"));
                    rows.add(row3);
                    markup.setKeyboard(rows);
                    editMessageText(chatId, messageId, text, markup);
                }
            } else {
                String text = "en".equals(lang) ?
                    "🏠 You haven't set a home city yet." :
                    "🏠 Вы еще не задали домашний город.";

                List<InlineKeyboardButton> row1 = new ArrayList<>();
                row1.add(createInlineButton("➕ " + ("en".equals(lang) ? "Set home city" : "Задать домашний город"), "settings_home_change"));
                rows.add(row1);
                List<InlineKeyboardButton> row2 = new ArrayList<>();
                row2.add(createInlineButton("🔙 " + ("en".equals(lang) ? "Back" : "Назад"), "settings_back"));
                rows.add(row2);
                markup.setKeyboard(rows);
                editMessageText(chatId, messageId, text, markup);
            }
            return;
        } else if (data.equals("settings_home_change")) {
            userStates.put(chatId, STATE_WAITING_HOME_CITY);
            editMessageText(chatId, messageId, "en".equals(lang) ?
                "🏠 Enter your home city name:" :
                "🏠 Введите название вашего домашнего города:");
            return;
        } else if (data.equals("cancel_home_city")) {
            userStates.remove(chatId);
            editMessageText(chatId, messageId, "en".equals(lang) ? "✅ Action cancelled." : "✅ Действие отменено.");
        } else if (reminders.handleButton(chatId, messageId, data, lang)) {
            return;
        } else if (data.equals("settings_home_delete")) {
            userService.removeHomeCity(chatId);
            User updatedUser = userService.getUser(chatId);
            showSettings(chatId, updatedUser.getLanguage(), updatedUser);
            return;
        } else if (data.equals("settings_timeformat")) {
            String currentFormat = user.getTimeFormat();
            String text = "en".equals(lang) ?
                "🕐 <b>Time format</b>\n\nChoose your preferred format:" :
                "🕐 <b>Формат времени</b>\n\nВыберите предпочтительный формат:";

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();

            List<InlineKeyboardButton> row1 = new ArrayList<>();
            String format24text = "24".equals(currentFormat) ? "✅ 24 " + ("en".equals(lang) ? "hours" : "часа") + " (14:30)" : "24 " + ("en".equals(lang) ? "hours" : "часа") + " (14:30)";
            row1.add(createInlineButton(format24text, "timeformat_24"));
            rows.add(row1);

            List<InlineKeyboardButton> row2 = new ArrayList<>();
            String format12text = "12".equals(currentFormat) ? "✅ 12 " + ("en".equals(lang) ? "hours (AM/PM)" : "часов (AM/PM)") + " (02:30 PM)" : "12 " + ("en".equals(lang) ? "hours (AM/PM)" : "часов (AM/PM)") + " (02:30 PM)";
            row2.add(createInlineButton(format12text, "timeformat_12"));
            rows.add(row2);

            List<InlineKeyboardButton> row3 = new ArrayList<>();
            row3.add(createInlineButton("🔙 " + ("en".equals(lang) ? "Back" : "Назад"), "settings_back_to_main"));
            rows.add(row3);

            markup.setKeyboard(rows);
            editMessageText(chatId, messageId, text, markup);
        } else if (data.equals("timeformat_24")) {
            userService.setTimeFormat(chatId, "24");
            User updatedUser = userService.getUser(chatId);
            editMessageText(chatId, messageId, updatedUser.getLanguage().equals("en") ?
                "✅ Time format changed to 24 hours" :
                "✅ Формат времени изменен на 24 часа");
        } else if (data.equals("timeformat_12")) {
            userService.setTimeFormat(chatId, "12");
            User updatedUser = userService.getUser(chatId);
            editMessageText(chatId, messageId, updatedUser.getLanguage().equals("en") ?
                "✅ Time format changed to 12 hours (AM/PM)" :
                "✅ Формат времени изменен на 12 часов (AM/PM)");
        } else if (data.equals("settings_back_to_main")) {
            User updatedUser = userService.getUser(chatId);
            showSettings(chatId, updatedUser.getLanguage(), updatedUser);
        } else if (data.equals("settings_card")) {
            showCardSettings(chatId, messageId, lang, user);
        } else if (data.equals("toggle_home_compare")) {
            boolean current = user.isShowHomeComparison();
            userService.setShowHomeComparison(chatId, !current);
            User updated = userService.getUser(chatId);
            String msg = "en".equals(lang) ?
                "✅ Home city compare: " + (!current ? "ON" : "OFF") :
                "✅ Сравнение с домом: " + (!current ? "ВКЛ" : "ВЫКЛ");
            editMessageText(chatId, messageId, msg);
            showCardSettings(chatId, messageId, lang, updated);
        } else if (data.equals("toggle_weather")) {
            Boolean current = user.getShowWeather();
            user.setShowWeather(current == null || !current);
            userService.saveUser(user);
            String msg = "en".equals(lang) ?
                "✅ Weather: " + (user.getShowWeather() ? "ON" : "OFF") :
                "✅ Погода: " + (user.getShowWeather() ? "ВКЛ" : "ВЫКЛ");
            editMessageText(chatId, messageId, msg);
            showCardSettings(chatId, messageId, lang, user);
        } else if (data.equals("toggle_sunrise")) {
            Boolean current = user.getShowSunriseSunset();
            user.setShowSunriseSunset(current == null || !current);
            userService.saveUser(user);
            String msg = "en".equals(lang) ?
                "✅ Sunrise/Sunset: " + (user.getShowSunriseSunset() ? "ON" : "OFF") :
                "✅ Восход/Закат: " + (user.getShowSunriseSunset() ? "ВКЛ" : "ВЫКЛ");
            editMessageText(chatId, messageId, msg);
            showCardSettings(chatId, messageId, lang, user);
        } else if (data.equals("toggle_landmark")) {
            Boolean current = user.getShowLandmark();
            user.setShowLandmark(current == null || !current);
            userService.saveUser(user);
            String msg = "en".equals(lang) ?
                "📸 Landmarks: " + (user.getShowLandmark() ? "ON" : "OFF") :
                "📸 Достопримечательности: " + (user.getShowLandmark() ? "ВКЛ" : "ВЫКЛ");
            editMessageText(chatId, messageId, msg);
            showCardSettings(chatId, messageId, lang, user);
        } else if (data.equals("settings_card_back")) {
            User updatedUser = userService.getUser(chatId);

            String currentLang = "en".equals(lang) ? "English" : "Русский";
            String currentTimeFormat = "24".equals(updatedUser.getTimeFormat()) ?
                ("en".equals(lang) ? "24 hours" : "24 часа") :
                ("en".equals(lang) ? "12 hours (AM/PM)" : "12 часов (AM/PM)");
            String homeCity = updatedUser.getHomeCity() != null ? updatedUser.getHomeCity() : ("en".equals(lang) ? "Not set" : "Не установлен");

            String text = "en".equals(lang) ?
                "⚙️ <b>Settings</b>\n\n" +
                "🌐 Language: " + currentLang + "\n" +
                "🕐 Time format: " + currentTimeFormat + "\n" +
                "🏠 Home city: " + homeCity :
                "⚙️ <b>Настройки</b>\n\n" +
                "🌐 Язык: " + currentLang + "\n" +
                "🕐 Формат времени: " + currentTimeFormat + "\n" +
                "🏠 Домашний город: " + homeCity;

            InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();

            List<InlineKeyboardButton> row1 = new ArrayList<>();
            row1.add(createInlineButton("🌐 " + ("en".equals(lang) ? "Language" : "Язык"), "settings_lang"));
            rows.add(row1);

            List<InlineKeyboardButton> row2 = new ArrayList<>();
            row2.add(createInlineButton("🕐 " + ("en".equals(lang) ? "Time format" : "Формат времени"), "settings_timeformat"));
            rows.add(row2);

            List<InlineKeyboardButton> rowCard = new ArrayList<>();
            rowCard.add(createInlineButton("🎨 " + ("en".equals(lang) ? "Card Settings" : "Настройки карточки"), "settings_card"));
            rows.add(rowCard);

            List<InlineKeyboardButton> rowBack = new ArrayList<>();
            rowBack.add(createInlineButton("🔙 " + ("en".equals(lang) ? "Back" : "Назад"), "settings_back"));
            rows.add(rowBack);

            markup.setKeyboard(rows);
            editMessageText(chatId, messageId, text, markup);
        } else if (data.equals("check_subscription")) {
            try {
                GetChatMember getChatMember = new GetChatMember();
                getChatMember.setChatId("@WorldTimeMap");
                getChatMember.setUserId(chatId);
                ChatMember member = execute(getChatMember);
                String status = member.getStatus();
                boolean isSubscribed = "member".equals(status) || "administrator".equals(status) || "creator".equals(status);

                if (isSubscribed) {
                    userService.setSubscribed(chatId, true);
                    userStates.remove(chatId);
                    editMessageText(chatId, messageId, "en".equals(lang) ? "✅ Subscription confirmed!" : "✅ Подписка подтверждена!");
                    User updatedUser = userService.getUser(chatId);
                    sendWelcome(chatId, updatedUser.getLanguage());
                } else {
                    String errorMsg = "en".equals(lang) ?
                        "❌ You are not subscribed to @WorldTimeMap yet.\n\nPlease subscribe and try again." :
                        "❌ Вы еще не подписаны на @WorldTimeMap.\n\nПожалуйста, подпишитесь и попробуйте снова.";
                    editMessageText(chatId, messageId, errorMsg);
                }
            } catch (TelegramApiException e) {
                log.error("Check subscription error: " + e.getMessage());
                editMessageText(chatId, messageId, "❌ Error checking subscription. Try again.");
            }
        } else if (data.equals("settings_back")) {
            deleteMessage(chatId, messageId);
            showSettings(chatId, lang, user);
        } else if (data.equals("settings_close")) {
            deleteMessage(chatId, messageId);
            sendMsg(chatId, "en".equals(lang) ? "🏠 Main menu:" : "🏠 Главное меню:", getMainMenuKeyboard(lang));
        } else if (data.equals("show_download")) {
            deleteMessage(chatId, messageId);
            showDownloadMenu(chatId, lang);
        } else if (data.equals("remove_fav:start")) {
            userStates.put(chatId, STATE_WAITING_REMOVE);
            sendMsg(chatId, "en".equals(lang) ?
                "🗑 Enter the name of the city to remove:" :
                "🗑 Введите название города, который нужно удалить:");
        } else if (data.startsWith("ticket_reply_") && chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID) {
            sendMsg(chatId, "Напишите ответ так:\n<code>/reply " + data.substring("ticket_reply_".length()) + " текст ответа</code>");
        } else if (data.startsWith("add_fav:")) {
            String cityName = data.substring(8);

            // Проверяем, есть ли город уже в избранном
            if (userService.hasFavorite(chatId, cityName)) {
                String msg = "en".equals(lang) ?
                    "⚠️ This city is already in your favorites." :
                    "⚠️ Этот город уже есть в вашем избранном.";
                sendMsg(chatId, msg);
            } else {
                userService.addFavorite(chatId, cityName);
                String displayName = cityName.substring(0, 1).toUpperCase() + cityName.substring(1);
                String msg = "en".equals(lang) ?
                    "✅ City <b>" + displayName + "</b> successfully added to favorites!" :
                    "✅ Город <b>" + displayName + "</b> успешно добавлен в избранное!";
                sendMsg(chatId, msg);
            }
        } else {
            // Если кнопка не обработана в handleCallback, передаём в onCallbackQueryReceived
            buttons.onButton(update.getCallbackQuery());
        }

    }

    private void addCityToFavorites(long chatId, String cityName, String lang) {
        if (cityName == null || cityName.isEmpty()) return;
        City city = cityService.findCity(cityName);
        if (city == null) {
            sendMsg(chatId, "en".equals(lang) ? "❌ City not found." : "❌ Город не найден.");
            return;
        }
        if (userService.hasFavorite(chatId, cityName)) {
            sendMsg(chatId, "en".equals(lang) ? "⚠️ Already in favorites." : "⚠️ Этот город уже в вашем избранном.");
        } else {
            userService.addFavorite(chatId, cityName);
            String displayName = cityService.getCityNameLocalized(city, lang);
            String msg = "en".equals(lang) ?
                "✅ City " + displayName + " successfully added to favorites!" :
                "✅ Город " + displayName + " успешно добавлен в избранное!";
            sendMsg(chatId, msg);
        }
    }


    private void showSettings(long chatId, String lang, User user) {
        String currentLang = "en".equals(user.getLanguage()) ? "English" : "Русский";
        String currentTimeFormat = "24".equals(user.getTimeFormat()) ?
            ("en".equals(lang) ? "24 hours" : "24 часа") :
            ("en".equals(lang) ? "12 hours (AM/PM)" : "12 часов (AM/PM)");

        String homeCity = user.getHomeCity() != null ? user.getHomeCity() : ("en".equals(lang) ? "Not set" : "Не установлен");
        String text = "en".equals(lang) ?
            "⚙️ <b>Settings</b>\n\n" +
            "🌐 Language: " + currentLang + "\n" +
            "🕐 Time format: " + currentTimeFormat + "\n" +
            "🏠 Home city: " + homeCity :
            "⚙️ <b>Настройки</b>\n\n" +
            "🌐 Язык: " + currentLang + "\n" +
            "🕐 Формат времени: " + currentTimeFormat + "\n" +
            "🏠 Домашний город: " + homeCity;

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        List<InlineKeyboardButton> row1 = new ArrayList<>();
        row1.add(createInlineButton("🌐 " + ("en".equals(lang) ? "Language" : "Язык"), "settings_lang"));
        rows.add(row1);

        List<InlineKeyboardButton> row2 = new ArrayList<>();
        row2.add(createInlineButton("🕐 " + ("en".equals(lang) ? "Time format" : "Формат времени"), "settings_timeformat"));
        rows.add(row2);

        List<InlineKeyboardButton> rowCard = new ArrayList<>();
        rowCard.add(createInlineButton("🎨 " + ("en".equals(lang) ? "Card Settings" : "Настройки карточки"), "settings_card"));
        rows.add(rowCard);

        List<InlineKeyboardButton> row3 = new ArrayList<>();
        row3.add(createInlineButton("🔙 " + ("en".equals(lang) ? "Back" : "Назад"), "settings_close"));
        rows.add(row3);

        markup.setKeyboard(rows);
        sendMsg(chatId, text, markup);
    }


    private void showCardSettings(long chatId, int messageId, String lang, User user) {
        String homeStatus = user.isShowHomeComparison() ? "✅" : "❌";
        String weatherStatus = (user.getShowWeather() != null && user.getShowWeather()) ? "✅" : "❌";
        String sunriseStatus = (user.getShowSunriseSunset() != null && user.getShowSunriseSunset()) ? "✅" : "❌";

        String text = "en".equals(lang) ?
            "🎨 <b>Card Settings</b>\n\nToggle what you want to see in the city card:" :
            "🎨 <b>Настройки карточки</b>\n\nВыберите, что отображать в карточке города:";

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        List<InlineKeyboardButton> row1 = new ArrayList<>();
        row1.add(createInlineButton("🏠 " + ("en".equals(lang) ? "Home City Compare" : "Сравнение с домом") + " " + homeStatus, "toggle_home_compare"));
        rows.add(row1);

        List<InlineKeyboardButton> row2 = new ArrayList<>();
        row2.add(createInlineButton("🌤️ " + ("en".equals(lang) ? "Weather" : "Погода") + " " + weatherStatus, "toggle_weather"));
        rows.add(row2);

        List<InlineKeyboardButton> row3 = new ArrayList<>();
        row3.add(createInlineButton("🌅 " + ("en".equals(lang) ? "Sunrise/Sunset" : "Восход/Закат") + " " + sunriseStatus, "toggle_sunrise"));
        rows.add(row3);


        List<InlineKeyboardButton> rowLandmark = new ArrayList<>();
        String landmarkStatus = (user.getShowLandmark() != null && user.getShowLandmark()) ? "✅" : "❌";
        rowLandmark.add(createInlineButton("📸 " + ("en".equals(lang) ? "Landmarks" : "Достопримечательности") + " " + landmarkStatus, "toggle_landmark"));
        rows.add(rowLandmark);
        List<InlineKeyboardButton> row4 = new ArrayList<>();
        row4.add(createInlineButton("🔙 " + ("en".equals(lang) ? "Back" : "Назад"), "settings_card_back"));
        rows.add(row4);

        markup.setKeyboard(rows);
        editMessageText(chatId, messageId, text, markup);
    }

    private void sendWelcome(long chatId, String lang) {
        String text = "en".equals(lang) ?
            "🌍 <b>Welcome to WorldTimeMap Bot!</b>\n\n👋 Hello! I track time anywhere in the world.\n\n✨ <b>Features:</b>\n🕐 Exact time in any city\n📅 Current date and day\n🗺️ Country and continent\n🌐 Timezone and difference\n⭐ Favorite cities\n📥 Download app\n🌐 Change language\n🔍 Inline mode via @" + botUsername + "\n\n📋 <b>Commands:</b>\n• /search_city Moscow\n• /view_favorites\n• /download - Get the app\n• /lang - Change language\n• /help - Help\n\n🚀 <b>Ready?</b> Use menu below 👇" :
            "🌍 <b>Добро пожаловать в WorldTimeMap Bot!</b>\n\n👋 Привет! Я отслеживаю время в любой точке мира.\n\n✨ <b>Возможности:</b>\n🕐 Точное время в любом городе\n📅 Текущая дата и день\n🗺️ Страна и материк\n🌐 Часовой пояс и разница\n⭐ Избранные города\n📥 Скачать приложение\n🌐 Сменить язык\n🔍 Inline-режим через @" + botUsername + "\n\n📋 <b>Команды:</b>\n• /search_city Москва\n• /view_favorites\n• /worldclock - Мировые часы\n• /download - Скачать приложение\n• /lang - Сменить язык\n• /help - Помощь\n\n🚀 <b>Готовы?</b> Используйте меню ниже 👇";
        sendMsg(chatId, text, getMainMenuKeyboard(lang));
    }

    private void deleteMessage(long chatId, int messageId) {
        try {
            var del = new org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage();
            del.setChatId(chatId);
            del.setMessageId(messageId);
            execute(del);
        } catch (Exception e) {
            log.warn("Delete message error: {}", e.getMessage());
        }
    }

    private void showDownloadMenu(long chatId, String lang) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(createInlineButton("💻 Windows", "download_windows")));
        rows.add(List.of(createInlineButton("📱 Android", "download_android")));
        rows.add(List.of(createInlineButton("🐧 Linux", "download_linux")));
        markup.setKeyboard(rows);
        String text = "en".equals(lang) ? "📥 <b>Download WorldTimeMap App</b>\n\nChoose your platform:" : "📥 <b>Скачать приложение WorldTimeMap</b>\n\nВыберите вашу платформу:";
        sendMsg(chatId, text, markup);
    }

    private void showWindowsInstructions(long chatId, String lang) {
        String text = "en".equals(lang) ?
            "💻 <b>Download for Windows</b>\n\n📥 <a href=\"\">Download file</a>\n\n<b>Instructions:</b>\n1. Click the link above\n2. Click the Download button\n3. Open the downloaded file\n4. Follow the installer instructions\n5. Launch the application" :
            "💻 <b>Скачать для Windows</b>\n\n📥 <a href=\"\">Скачать файл</a>\n\n<b>Инструкция:</b>\n1. Нажмите на ссылку выше\n2. Нажмите кнопку Скачать\n3. Откройте скачанный файл\n4. Следуйте инструкциям установщика\n5. Запустите приложение";
        sendMsg(chatId, text, getBackKeyboard(lang));
    }

    private void showAndroidInstructions(long chatId, String lang) {
        String text = "en".equals(lang) ?
            "📱 <b>Download for Android</b>\n\n📥 <a href=\"\">Download APK</a>\n\n<b>Instructions:</b>\n1. Click the link above\n2. Click Download\n3. Open phone settings\n4. Allow installation from unknown sources\n5. Open the downloaded APK file\n6. Tap Install" :
            "📱 <b>Скачать для Android</b>\n\n📥 <a href=\"\">Скачать APK</a>\n\n<b>Инструкция:</b>\n1. Нажмите на ссылку выше\n2. Нажмите Скачать\n3. Откройте настройки телефона\n4. Разрешите установку из неизвестных источников\n5. Откройте скачанный APK файл\n6. Нажмите Установить";
        sendMsg(chatId, text, getBackKeyboard(lang));
    }

    private void showLinuxInstructions(long chatId, String lang) {
        String text = "en".equals(lang) ?
            "🐧 <b>Download for Linux</b>\n\n📥 <a href=\"\">Download file</a>\n\n<b>Instructions:</b>\n1. Click the link above\n2. Click Download\n3. Open terminal in the folder with the file\n4. Make the file executable: <code>chmod +x worldatlas-linux</code>\n5. Run: <code>./worldatlas-linux</code>" :
            "🐧 <b>Скачать для Linux</b>\n\n📥 <a href=\"\">Скачать файл</a>\n\n<b>Инструкция:</b>\n1. Нажмите на ссылку выше\n2. Нажмите Скачать\n3. Откройте терминал в папке с файлом\n4. Сделайте файл исполняемым: <code>chmod +x worldatlas-linux</code>\n5. Запустите: <code>./worldatlas-linux</code>";
        sendMsg(chatId, text, getBackKeyboard(lang));
    }

    private void sendBroadcast(String text, String lang) {
        List<User> users = userService.getAllUsers();
        int successCount = 0;
        for (User u : users) {
            if (!u.isBanned() || u.getChatId().equals(UserService.MAIN_ADMIN_ID)) {
                try {
                    SendMessage msg = new SendMessage();
                    msg.setChatId(u.getChatId());
                    msg.setText("📢 <b>Объявление / Announcement</b>\n\n" + text);
                    msg.setParseMode("HTML");
                    execute(msg);
                    successCount++;
                    Thread.sleep(30);
                } catch (Exception e) { log.error("Failed to send to {}", u.getChatId()); }
            }
        }
        sendMsg(UserService.MAIN_ADMIN_ID, "✅ Рассылка завершена. Отправлено: " + successCount + " / " + users.size());
    }

    void notifyAdmin(String message) {
        try {
            SendMessage msg = new SendMessage();
            msg.setChatId(String.valueOf(UserService.MAIN_ADMIN_ID));
            msg.setText(message);
            msg.setParseMode("HTML");
            execute(msg);
        } catch (Exception e) { log.warn("Не удалось отправить уведомление админу: {}", e.getMessage()); }
    }

    InlineKeyboardButton createInlineButton(String text, String callbackData) {
        InlineKeyboardButton btn = new InlineKeyboardButton();
        btn.setText(text);
        if (callbackData.startsWith("http://") || callbackData.startsWith("https://")) {
            btn.setUrl(callbackData);
        } else {
            btn.setCallbackData(callbackData);
        }
        return btn;
    }


    ReplyKeyboardMarkup getMainMenuKeyboard(String lang) {
        ReplyKeyboardMarkup markup = new ReplyKeyboardMarkup();
        markup.setResizeKeyboard(true);
        List<KeyboardRow> rows = new ArrayList<>();
        if ("en".equals(lang)) {
            rows.add(createRow("🔍 Search", "⭐ Favorites"));
            rows.add(createRow("📥 Download", "⚙️ Settings"));
            rows.add(createRow("🏙️ Custom City", "📖 Help"));
            rows.add(createRow("💬 Support", "❌ Cancel"));
        } else {
            rows.add(createRow("🔍 Поиск", "⭐ Избранное"));
            rows.add(createRow("📥 Скачать", "⚙️ Настройки"));
            rows.add(createRow("🏙️ Пользовательский город", "📖 Помощь"));
            rows.add(createRow("💬 Поддержка", "❌ Отмена"));
        }

        markup.setKeyboard(rows);
        return markup;
    }

    private KeyboardRow createRow(String btn1, String btn2) {
        KeyboardRow row = new KeyboardRow();
        row.add(new KeyboardButton(btn1));
        row.add(new KeyboardButton(btn2));
        return row;
    }


    void handleDownloadCallback(Long chatId, String data, String lang) {
        boolean en = "en".equals(lang);
        String android = "https://drive.google.com/file/d/1cHzF9ba-91bKSv_3G7Wn7-fEfNPDHETR/view";
        String windows = "https://drive.google.com/file/d/1H_-f3yTqhGvstVwLw37paltGU5TQHgWD/view";
        String linux   = "https://drive.google.com/file/d/1RcrcCoRjAmLccIXpkgn0__2JW7QDdAWS/view";
        String txt;
        if ("download_windows".equals(data)) {
            txt = en
                ? "\ud83d\udcbb <b>Windows</b>\n\n\ud83d\udce5 <a href=\"" + windows + "\">Download installer (.exe)</a>\n\n1. Open the link and press Download\n2. Run the file\n3. Follow setup and launch"
                : "\ud83d\udcbb <b>Windows</b>\n\n\ud83d\udce5 <a href=\"" + windows + "\">\u0421\u043a\u0430\u0447\u0430\u0442\u044c \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u0449\u0438\u043a (.exe)</a>\n\n1. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 \u0441\u0441\u044b\u043b\u043a\u0443 \u0438 \u043d\u0430\u0436\u043c\u0438\u0442\u0435 \u0421\u043a\u0430\u0447\u0430\u0442\u044c\n2. \u0417\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u0435 \u0444\u0430\u0439\u043b\n3. \u0421\u043b\u0435\u0434\u0443\u0439\u0442\u0435 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u043a\u0435 \u0438 \u0437\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u0435";
        } else if ("download_android".equals(data)) {
            txt = en
                ? "\ud83d\udcf1 <b>Android</b>\n\n\ud83d\udce5 <a href=\"" + android + "\">Download APK</a>\n\n1. Open the link and download the file\n2. Allow install from unknown sources\n3. Open the APK and install"
                : "\ud83d\udcf1 <b>Android</b>\n\n\ud83d\udce5 <a href=\"" + android + "\">\u0421\u043a\u0430\u0447\u0430\u0442\u044c APK</a>\n\n1. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 \u0441\u0441\u044b\u043b\u043a\u0443 \u0438 \u0441\u043a\u0430\u0447\u0430\u0439\u0442\u0435 \u0444\u0430\u0439\u043b\n2. \u0420\u0430\u0437\u0440\u0435\u0448\u0438\u0442\u0435 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u043a\u0443 \u0438\u0437 \u043d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u044b\u0445 \u0438\u0441\u0442\u043e\u0447\u043d\u0438\u043a\u043e\u0432\n3. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 APK \u0438 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u0435";
        } else {
            txt = en
                ? "\ud83d\udc27 <b>Linux</b>\n\n\ud83d\udce5 <a href=\"" + linux + "\">Download AppImage / archive</a>\n\n1. Open the link and download\n2. Make it executable: <code>chmod +x file</code>\n3. Run it"
                : "\ud83d\udc27 <b>Linux</b>\n\n\ud83d\udce5 <a href=\"" + linux + "\">\u0421\u043a\u0430\u0447\u0430\u0442\u044c AppImage / \u0430\u0440\u0445\u0438\u0432</a>\n\n1. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 \u0441\u0441\u044b\u043b\u043a\u0443 \u0438 \u0441\u043a\u0430\u0447\u0430\u0439\u0442\u0435\n2. \u0421\u0434\u0435\u043b\u0430\u0439\u0442\u0435 \u0444\u0430\u0439\u043b \u0438\u0441\u043f\u043e\u043b\u043d\u044f\u0435\u043c\u044b\u043c: <code>chmod +x \u0444\u0430\u0439\u043b</code>\n3. \u0417\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u0435 \u0435\u0433\u043e";
        }
        sendMsg(chatId, txt);
    }

    private InlineKeyboardMarkup getCityActionsKeyboard(String cityName, String lang) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        List<InlineKeyboardButton> row = new ArrayList<>();
        row.add(createInlineButton("en".equals(lang) ? "⭐ Add to Favorites" : "⭐ В избранное", "add_fav:" + cityName));
        rows.add(row);
        markup.setKeyboard(rows);
        return markup;
    }

    private InlineKeyboardMarkup getBackKeyboard(String lang) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        InlineKeyboardButton backBtn = new InlineKeyboardButton();
        backBtn.setText("en".equals(lang) ? "⬅️ Back" : "⬅️ Назад");
        backBtn.setCallbackData("show_download");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        List<InlineKeyboardButton> row = new ArrayList<>();
        row.add(backBtn);
        rows.add(row);
        markup.setKeyboard(rows);
        return markup;
    }


    /** Сообщение о городе: два фото в одной картинке, легенда и кнопка «В избранное». */
    private void sendCityCard(long chatId, String text, String cityName, String lang) {
        InlineKeyboardMarkup keyboard = getCityActionsKeyboard(cityName, lang);
        // лимит подписи Telegram — 1024 символа без HTML-тегов
        boolean fits = text.replaceAll("<[^>]+>", "").length() <= 1024;
        User u = userService.getUser(chatId);
        if (u != null && Boolean.FALSE.equals(u.getShowLandmark())) {
            sendMsg(chatId, text, keyboard);
            return;
        }
        String key = cityName.toLowerCase() + "|" + lang;

        // картинка уже есть в Telegram — отправляем всё одним сообщением
        String fileId = cardPhotoIds.computeIfAbsent(key, landmarkService::getCardFileId);
        if (fileId != null) {
            try {
                var photo = new org.telegram.telegrambots.meta.api.methods.send.SendPhoto();
                photo.setChatId(String.valueOf(chatId));
                photo.setPhoto(new org.telegram.telegrambots.meta.api.objects.InputFile(fileId));
                if (fits) {
                    photo.setCaption(text);
                    photo.setParseMode("HTML");
                    photo.setReplyMarkup(keyboard);
                }
                execute(photo);
                if (!fits) sendMsg(chatId, text, keyboard);
                return;
            } catch (Exception e) {
                cardPhotoIds.remove(key);
                log.warn("Cached photo failed for {}: {}", cityName, e.getMessage());
            }
        }

        // первый раз: сразу отвечаем текстом, фото готовим в фоне
        Integer messageId = null;
        try {
            SendMessage msg = new SendMessage();
            msg.setChatId(String.valueOf(chatId));
            msg.setText(text);
            msg.setParseMode("HTML");
            msg.setReplyMarkup(keyboard);
            messageId = execute(msg).getMessageId();
        } catch (TelegramApiException e) {
            log.error("Send error: {}", e.getMessage());
            return;
        }
        Integer target = fits ? messageId : null;
        photoWorkers.execute(() -> attachPhoto(chatId, target, text, keyboard, cityName, lang, key));
    }

    /** Добавляет фото к уже отправленному сообщению (messageId == null — отдельным сообщением). */
    private void attachPhoto(long chatId, Integer messageId, String text, InlineKeyboardMarkup keyboard,
                             String cityName, String lang, String key) {
        try {
            List<String> urls = cityPhotos(cityName, lang);
            if (urls.isEmpty()) return;
            byte[] collage = urls.size() >= 2 ? PhotoCollage.stack(urls.get(0), urls.get(1)) : null;
            Message sent = null;
            if (messageId != null) {
                var media = new org.telegram.telegrambots.meta.api.objects.media.InputMediaPhoto();
                if (collage != null) media.setMedia(new java.io.ByteArrayInputStream(collage), "city.jpg");
                else media.setMedia(urls.get(0));
                media.setCaption(text);
                media.setParseMode("HTML");
                var edit = new org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageMedia();
                edit.setChatId(String.valueOf(chatId));
                edit.setMessageId(messageId);
                edit.setMedia(media);
                edit.setReplyMarkup(keyboard);
                if (execute(edit) instanceof Message edited) sent = edited;
            } else {
                var photo = new org.telegram.telegrambots.meta.api.methods.send.SendPhoto();
                photo.setChatId(String.valueOf(chatId));
                photo.setPhoto(collage != null
                    ? new org.telegram.telegrambots.meta.api.objects.InputFile(new java.io.ByteArrayInputStream(collage), "city.jpg")
                    : new org.telegram.telegrambots.meta.api.objects.InputFile(urls.get(0)));
                sent = execute(photo);
            }
            if (collage != null && sent != null && sent.getPhoto() != null && !sent.getPhoto().isEmpty()) {
                String id = sent.getPhoto().get(sent.getPhoto().size() - 1).getFileId();
                cardPhotoIds.put(key, id);
                landmarkService.saveCardFileId(key, id);
            }
        } catch (Exception e) {
            log.warn("Photo failed for {}: {}", cityName, e.getMessage());
        }
    }

    /** До 2 фото: главное фото города и самое известное место. */
    private List<String> cityPhotos(String cityName, String lang) {
        List<String> urls = new ArrayList<>();
        try {
            String main = landmarkService.getCityImageUrl(cityName, lang);
            if (main != null && !main.isEmpty()) urls.add(main);
            City city = cityService.findCity(cityName);
            if (city != null) {
                for (var place : landmarkService.getLandmarks(cityService.getCityNameLocalized(city, lang), lang)) {
                    if (urls.size() >= 2) break;
                    if (!urls.contains(place.get("image"))) urls.add(place.get("image"));
                }
            }
        } catch (Exception e) {
            log.warn("Photo lookup failed for {}: {}", cityName, e.getMessage());
        }
        return urls;
    }


    void logCommandUsage(String command, Long chatId) {
        background.execute(() -> saveCommandUsage(command, chatId));
    }

    private void saveCommandUsage(String command, Long chatId) {
        try {
            com.worldatlas.bot.entity.CommandUsage usage =
                new com.worldatlas.bot.entity.CommandUsage(command, chatId);
            commandUsageRepository.save(usage);
        } catch (Exception e) {
            System.out.println("⚠️ Failed to log command usage: " + e.getMessage());
        }
    }

    private String maskChatId(Long chatId) {
        if (chatId == null) return "null";
        String s = String.valueOf(chatId);
        return s.length() > 4 ? "***" + s.substring(s.length() - 4) : "***";
    }

    private String maskUsername(String username) {
        if (username == null || username.isEmpty()) return "@***";
        return "@" + (username.length() > 3 ? username.substring(0, 2) + "***" : "***");
    }

    private void logSecurityEvent(String event, Long chatId, String details) {
        System.out.println("🔒 SECURITY | " + event + " | chatId=" + maskChatId(chatId) + " | " + details);
    }
    void sendMsg(long chatId, String text) {
        try {
            SendMessage msg = new SendMessage();
            msg.setChatId(chatId);
            msg.setText(text);
            msg.setParseMode("HTML");
            execute(msg);
        } catch (TelegramApiException e) { log.error("Send error: {}", e.getMessage()); }
    }

    void sendMsg(long chatId, String text, ReplyKeyboardMarkup markup) {
        try {
            SendMessage msg = new SendMessage();
            msg.setChatId(chatId);
            msg.setText(text);
            msg.setParseMode("HTML");
            msg.setReplyMarkup(markup);
            execute(msg);
        } catch (TelegramApiException e) { log.error("Send error: {}", e.getMessage()); }
    }

    void sendMsg(long chatId, String text, InlineKeyboardMarkup markup) {
        try {
            SendMessage msg = new SendMessage();
            msg.setChatId(chatId);
            msg.setText(text);
            msg.setParseMode("HTML");
            msg.setReplyMarkup(markup);
            execute(msg);
        } catch (TelegramApiException e) { log.error("Send error: {}", e.getMessage()); }
    }

    void editMessageText(long chatId, int messageId, String text, InlineKeyboardMarkup markup) {
        try {
            EditMessageText editMessage = new EditMessageText();
            editMessage.setChatId(String.valueOf(chatId));
            editMessage.setMessageId(messageId);
            editMessage.setText(text);
            editMessage.setParseMode("HTML");
            editMessage.setReplyMarkup(markup);
            execute(editMessage);
        } catch (TelegramApiException e) {
            log.error("Edit message error: " + e.getMessage());
        }
    }

    void editMessageText(long chatId, int messageId, String text) {
        try {
            EditMessageText msg = new EditMessageText();
            msg.setChatId(chatId);
            msg.setMessageId(messageId);
            msg.setText(text);
            msg.setParseMode("HTML");
            execute(msg);
        } catch (TelegramApiException e) { log.error("Edit error: {}", e.getMessage()); }
    }

    void answerCallback(String callbackId) {
        try {
            org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery answer = new org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery();
            answer.setCallbackQueryId(callbackId);
            answer.setShowAlert(false);
            execute(answer);
        } catch (Exception ignored) {}
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.substring(0, 1).toUpperCase() + s.substring(1);
    }

    private void handleInlineQuery(InlineQuery inlineQuery) {
        String query = inlineQuery.getQuery().trim();
        if (query.length() < 2) return;
        List<City> cities = cityService.searchCities(query);
        List<InlineQueryResult> results = new ArrayList<>();
        int limit = Math.min(cities.size(), 30);

        for (int i = 0; i < limit; i++) {
            City city = cities.get(i);
            try {
                String lang = "en"; // По умолчанию английский для inline

                // Получаем информацию о городе с погодой
                String cityInfo = cityService.getCityInfoWithWeather(city, lang, "24", null);

                // Форматируем для inline результата
                String displayName = cityService.getCityNameLocalized(city, lang);
                String countryName = cityService.getCountryLocalized(city, lang);

                // Извлекаем время из cityInfo
                String timeStr = "";
                if (cityInfo.contains("🕐")) {
                    int start = cityInfo.indexOf("🕐") + 2;
                    int end = cityInfo.indexOf("|", start);
                    if (end > start) {
                        timeStr = cityInfo.substring(start, end).trim();
                    }
                }

                // Извлекаем погоду если есть
                String weatherInfo = "";
                if (cityInfo.contains("🌤️")) {
                    int start = cityInfo.indexOf("🌤️");
                    int end = cityInfo.indexOf("\n\n", start);
                    if (end > start) {
                        weatherInfo = cityInfo.substring(start, end).replace("\n", " | ").trim();
                    }
                }

                String description = countryName + " • " + (timeStr.isEmpty() ? "N/A" : timeStr);
                if (!weatherInfo.isEmpty()) {
                    description += " • " + weatherInfo;
                }

                InlineQueryResultArticle article = new InlineQueryResultArticle();
                article.setId(String.valueOf(i));
                article.setTitle(displayName);
                article.setDescription(description);

                InputTextMessageContent content = new InputTextMessageContent();
                content.setMessageText(cityInfo);
                content.setParseMode("HTML");
                article.setInputMessageContent(content);

                results.add(article);
            } catch (Exception e) {
                log.warn("Error processing inline result for city {}: {}", city.getName(), e.getMessage());
            }
        }
        try {
            AnswerInlineQuery answer = new AnswerInlineQuery();
            answer.setInlineQueryId(inlineQuery.getId());
            answer.setResults(results);
            answer.setCacheTime(60);
            execute(answer);
        } catch (TelegramApiException e) { log.error("Inline error: {}", e.getMessage()); }
    }




    /**
     * Безопасная отправка сообщения с автоматическим retry
     */
    private <T extends java.io.Serializable> T safeExecute(org.telegram.telegrambots.meta.api.methods.BotApiMethod<T> method) {
        try {
            return retryService.executeWithRetry(this, method);
        } catch (Exception e) {
            log.error("Failed to execute after retries: {}", e.getMessage());
            return null;
        }
    }


    private InlineKeyboardMarkup getSettingsKeyboard(String lang, User user) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        List<InlineKeyboardButton> row1 = new ArrayList<>();
        row1.add(createInlineButton("🌐 " + ("en".equals(lang) ? "Language" : "Язык"), "settings_lang"));
        rows.add(row1);

        List<InlineKeyboardButton> row2 = new ArrayList<>();
        row2.add(createInlineButton("🕐 " + ("en".equals(lang) ? "Time format" : "Формат времени"), "settings_timeformat"));
        rows.add(row2);

        List<InlineKeyboardButton> rowCard = new ArrayList<>();
        rowCard.add(createInlineButton("🎨 " + ("en".equals(lang) ? "Card Settings" : "Настройки карточки"), "settings_card"));
        rows.add(rowCard);

        List<InlineKeyboardButton> rowHome = new ArrayList<>();
        rowHome.add(createInlineButton("🏠 " + ("en".equals(lang) ? "Home city" : "Домашний город"), "settings_home"));
        rows.add(rowHome);

        markup.setKeyboard(rows);
        return markup;
    }

    private void editSettingsMessage(long chatId, int messageId, String lang, User user) {
        String currentLang = "en".equals(user.getLanguage()) ? "English" : "Русский";
        String currentTimeFormat = "24".equals(user.getTimeFormat()) ?
            ("en".equals(lang) ? "24 hours" : "24 часа") :
            ("en".equals(lang) ? "12 hours (AM/PM)" : "12 часов (AM/PM)");

        String homeCity = user.getHomeCity() != null ? user.getHomeCity() : ("en".equals(lang) ? "Not set" : "Не установлен");
        String text = "en".equals(lang) ?
            "⚙️ <b>Settings</b>\n\n" +
            "🌐 Language: " + currentLang + "\n" +
            "🕐 Time format: " + currentTimeFormat + "\n" +
            "🏠 Home city: " + homeCity :
            "⚙️ <b>Настройки</b>\n\n" +
            "🌐 Язык: " + currentLang + "\n" +
            "🕐 Формат времени: " + currentTimeFormat + "\n" +
            "🏠 Домашний город: " + homeCity;

        editMessageText(chatId, messageId, text, getSettingsKeyboard(lang, user));
    }


    public void onPreCheckoutQuery(org.telegram.telegrambots.meta.api.objects.payments.PreCheckoutQuery preCheckoutQuery) {
        try {
            // Always approve star payments
            org.telegram.telegrambots.meta.api.methods.AnswerPreCheckoutQuery answer =
                new org.telegram.telegrambots.meta.api.methods.AnswerPreCheckoutQuery();
            answer.setPreCheckoutQueryId(preCheckoutQuery.getId());
            answer.setOk(true);
            execute(answer);
            System.out.println("✅ PreCheckout approved for " + preCheckoutQuery.getFrom().getId());
        } catch (Exception e) {
            System.out.println("❌ PreCheckout error: " + e.getMessage());
        }
    }


    /** /digest, /digest 08:00, /digest off */
    private void handleDigest(Long chatId, String arg, User user, String lang) {
        boolean en = "en".equals(lang);
        if (arg.equals("off")) {
            digestService.unsubscribe(chatId);
            sendMsg(chatId, en ? "✅ Morning summary is off." : "✅ Утренняя сводка отключена.");
            return;
        }
        if (arg.isEmpty()) {
            String time = digestService.timeOf(chatId);
            String status = time == null
                ? (en ? "Morning summary is off." : "Утренняя сводка отключена.")
                : (en ? "Morning summary arrives at " + time + "." : "Сводка приходит в " + time + ".");
            sendMsg(chatId, status + (en
                ? "\n\n/digest 08:00 to set the time\n/digest off to stop"
                : "\n\n/digest 08:00 — задать время\n/digest off — отключить"));
            return;
        }
        java.time.LocalTime time;
        try {
            time = java.time.LocalTime.parse(arg, java.time.format.DateTimeFormatter.ofPattern("H:mm"));
        } catch (Exception e) {
            sendMsg(chatId, en ? "❌ Type the time like this: /digest 08:00" : "❌ Напишите время так: /digest 08:00");
            return;
        }
        City home = cityService.homeCity(user);
        if (home == null) {
            sendMsg(chatId, en ? "First set your home city: /home" : "Сначала задайте домашний город: /home");
            return;
        }
        digestService.subscribe(chatId, time, java.time.ZoneId.of(home.getTimezone()));
        sendMsg(chatId, en
            ? "✅ I will send your favorite cities daily at " + arg + " (your home time)."
            : "✅ Буду присылать избранные города каждый день в " + arg + " по вашему домашнему времени.");
    }

    /** Часовой пояс домашнего города пользователь всегда вводит сам. */
    private void askHomeTimezone(Long chatId, String cityName, String lang) {
        userStates.put(chatId, STATE_WAITING_HOME_TZ + ":" + cityName);
        sendMsg(chatId, "en".equals(lang) ?
            "🕐 Now type your timezone, for example UTC+7 or Asia/Novosibirsk:" :
            "🕐 Теперь введите свой часовой пояс, например UTC+7 или Asia/Novosibirsk:");
    }
}

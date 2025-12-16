package org.example;

import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Contact;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardRemove;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LeasingBOT extends TelegramLongPollingBot {
    private final String BOT_USERNAME = "Sklad";
    private final String BOT_TOKEN = "7781330228:AAHCJWPYVOBJuUlSkHQWoT-y_kjwuC6UEQ4";

    private Map<Long, UserState> userStates = new HashMap<>();
    private Map<Long, PropertyData> propertyData = new HashMap<>();
    private Map<Long, BookingData> bookingData = new HashMap<>();

    private enum UserState {
        NONE,
        AWAITING_ADMIN_FULLNAME,
        AWAITING_PHONE,
        ADD_PROPERTY_TITLE,
        ADD_PROPERTY_DESCRIPTION,
        ADD_PROPERTY_ADDRESS,
        ADD_PROPERTY_PRICE,
        ADD_PROPERTY_ROOMS,
        ADD_PROPERTY_AREA,
        ADD_PROPERTY_TYPE,
        AWAITING_BOOKING_START_DATE,
        AWAITING_BOOKING_END_DATE
    }

    private static class PropertyData {
        String title;
        String description;
        String address;
        double price;
        int rooms;
        double area;
        String type;
    }

    private static class BookingData {
        int propertyId;
        String startDate;
        String endDate;
    }

    @Override
    public String getBotUsername() {
        return BOT_USERNAME;
    }

    @Override
    public String getBotToken() {
        return BOT_TOKEN;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (update.hasCallbackQuery()) {
            handleCallbackQuery(update.getCallbackQuery().getMessage().getChatId(),
                    update.getCallbackQuery().getData(),
                    update.getCallbackQuery().getMessage().getMessageId());
            return;
        }

        if (update.hasMessage()) {
            long chatId = update.getMessage().getChatId();
            String username = update.getMessage().getFrom().getUserName();
            String fullName = update.getMessage().getFrom().getFirstName() + " " +
                    update.getMessage().getFrom().getLastName();

            if (update.getMessage().hasContact()) {
                handleContact(chatId, update.getMessage().getContact());
                return;
            }

            if (update.getMessage().hasText()) {
                String messageText = update.getMessage().getText();

                LeasingDB.addOrUpdateUser(chatId, username, fullName);

                UserState currentState = userStates.getOrDefault(chatId, UserState.NONE);

                if (currentState != UserState.NONE) {
                    handleUserState(chatId, messageText, currentState, username);
                    return;
                }

                switch (messageText) {
                    case "/start":
                        handleStartCommand(chatId);
                        break;
                    case "/admin":
                        handleAdminPanel(chatId);
                        break;
                    case "🔍 Поиск недвижимости":
                        handleSearchCommand(chatId);
                        break;
                    case "📋 Мои брони":
                        handleMyBookingsCommand(chatId);
                        break;
                    case "📊 Статистика":
                        sendStatistics(chatId);
                        break;
                    case "👥 Пользователи":
                        sendUsersInfo(chatId);
                        break;
                    case "⚙️ Управление админами":
                        sendAdminManagement(chatId);
                        break;
                    case "🏠 Добавить недвижимость":
                        startAddProperty(chatId);
                        break;
                    case "🔙 Назад":
                        if (LeasingDB.isAdmin(chatId)) {
                            handleAdminPanel(chatId);
                        } else {
                            sendWelcomeMessage(chatId);
                        }
                        break;
                    default:
                        if (messageText.startsWith("/addadmin ")) {
                            handleAddAdmin(chatId, messageText, username);
                        } else if (messageText.startsWith("/removeadmin ")) {
                            handleRemoveAdmin(chatId, messageText);
                        } else if (messageText.equals("/search")) {
                            handleSearchCommand(chatId);
                        } else {
                            sendDefaultMessage(chatId);
                        }
                }
            }
        }
    }

    private void handleCallbackQuery(long chatId, String data, int messageId) {
        if (data.startsWith("book_")) {
            int propertyId = Integer.parseInt(data.substring(5));
            startBookingProcess(chatId, propertyId, messageId);
        }
    }

    private void handleStartCommand(long chatId) {
        if (!LeasingDB.userExists(chatId)) {
            requestPhoneNumber(chatId);
        } else {
            sendWelcomeMessage(chatId);
        }
    }

    private void handleSearchCommand(long chatId) {
        List<LeasingDB.Property> properties = LeasingDB.getAvailableProperties();

        if (properties.isEmpty()) {
            sendMessageWithKeyboard(chatId, "🏠 На данный момент нет доступной недвижимости для аренды.", getUserKeyboard(chatId));
            return;
        }

        sendMessageWithKeyboard(chatId, "🏠 Доступная недвижимость для аренды:\n", getUserKeyboard(chatId));

        for (LeasingDB.Property property : properties) {
            String propertyInfo = String.format("""
                🏷️ %s
                📍 %s
                💰 %.2f руб/мес
                🔢 %d комнат
                📏 %.1f м²
                🏘️ %s
                📝 %s
                """, property.title, property.address, property.price,
                    property.rooms, property.area, property.type, property.description);

            InlineKeyboardMarkup inlineKeyboard = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<InlineKeyboardButton> row = new ArrayList<>();

            InlineKeyboardButton bookButton = new InlineKeyboardButton();
            bookButton.setText("✅ Забронировать");
            bookButton.setCallbackData("book_" + property.id);
            row.add(bookButton);

            rows.add(row);
            inlineKeyboard.setKeyboard(rows);

            SendMessage message = new SendMessage();
            message.setChatId(chatId);
            message.setText(propertyInfo);
            message.setReplyMarkup(inlineKeyboard);

            try {
                execute(message);
            } catch (TelegramApiException e) {
                System.out.println("Ошибка отправки сообщения с недвижимостью: " + e.getMessage());
            }
        }
    }

    private void handleMyBookingsCommand(long chatId) {
        System.out.println("📋 Запрос бронирований для пользователя: " + chatId);

        LeasingDB.debugAllBookings();

        List<LeasingDB.Booking> bookings = LeasingDB.getUserBookings(chatId);

        if (bookings.isEmpty()) {
            System.out.println("ℹ️ Бронирования не найдены для пользователя: " + chatId);
            sendMessageWithKeyboard(chatId, "📋 У вас пока нет активных бронирований.", getUserKeyboard(chatId));
            return;
        }

        System.out.println("✅ Найдено бронирований: " + bookings.size());
        sendMessageWithKeyboard(chatId, "📋 Ваши бронирования:\n", getUserKeyboard(chatId));

        for (LeasingDB.Booking booking : bookings) {
            String bookingInfo = String.format("""
            🏷️ %s
            📍 %s
            💰 %.2f руб/мес
            🔢 %d комнат
            📏 %.1f м²
            🏘️ %s
            🗓️ Период: с %s по %s
            📊 Статус: %s
            """, booking.propertyTitle, booking.propertyAddress, booking.propertyPrice,
                    booking.propertyRooms, booking.propertyArea, booking.propertyType,
                    booking.startDate, booking.endDate, getStatusEmoji(booking.status));

            sendMessage(chatId, bookingInfo);
        }
    }

    private String getStatusEmoji(String status) {
        switch (status) {
            case "active": return "✅ Активно";
            case "completed": return "🏁 Завершено";
            case "cancelled": return "❌ Отменено";
            default: return status;
        }
    }

    private void startBookingProcess(long chatId, int propertyId, int messageId) {
        LeasingDB.Property property = LeasingDB.getPropertyById(propertyId);
        if (property == null) {
            sendMessage(chatId, "❌ Ошибка: недвижимость не найдена.");
            return;
        }

        BookingData booking = new BookingData();
        booking.propertyId = propertyId;
        bookingData.put(chatId, booking);
        userStates.put(chatId, UserState.AWAITING_BOOKING_START_DATE);

        sendMessage(chatId, String.format("""
            🗓️ Бронирование: %s
            📍 Адрес: %s
            
            Введите дату начала аренды в формате ДД.ММ.ГГГГ:
            Пример: 15.12.2024
            """, property.title, property.address));
    }

    private void requestPhoneNumber(long chatId) {
        String requestText = """
            📱 Для продолжения работы с ботом нам нужен ваш номер телефона
                        
            Это необходимо для:
            • Связи с вами по вопросам аренды
            • Уведомлений о статусе заявок
            • Безопасности и подтверждения личности
                        
            Пожалуйста, нажмите кнопку ниже чтобы поделиться номером телефона:
            """;

        ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
        List<KeyboardRow> keyboard = new ArrayList<>();

        KeyboardRow row = new KeyboardRow();
        KeyboardButton phoneButton = new KeyboardButton("📱 Поделиться номером телефона");
        phoneButton.setRequestContact(true);
        row.add(phoneButton);

        keyboard.add(row);

        keyboardMarkup.setKeyboard(keyboard);
        keyboardMarkup.setResizeKeyboard(true);
        keyboardMarkup.setOneTimeKeyboard(true);

        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(requestText);
        message.setReplyMarkup(keyboardMarkup);

        try {
            execute(message);
        } catch (TelegramApiException e) {
            System.out.println("Ошибка отправки запроса телефона: " + e.getMessage());
        }
    }

    private void handleContact(long chatId, Contact contact) {
        String phoneNumber = contact.getPhoneNumber();

        if (LeasingDB.updateUserPhone(chatId, phoneNumber)) {
            ReplyKeyboardRemove removeKeyboard = new ReplyKeyboardRemove();
            removeKeyboard.setRemoveKeyboard(true);

            SendMessage successMessage = new SendMessage();
            successMessage.setChatId(chatId);
            successMessage.setText("✅ Спасибо! Ваш номер телефона сохранен.\n\n" +
                    "Теперь вы можете полноценно использовать бота!");
            successMessage.setReplyMarkup(removeKeyboard);

            try {
                execute(successMessage);
                sendWelcomeMessage(chatId);
            } catch (TelegramApiException e) {
                System.out.println("Ошибка отправки сообщения: " + e.getMessage());
            }
        } else {
            sendMessage(chatId, "❌ Произошла ошибка при сохранении номера телефона. Попробуйте еще раз.");
        }
    }

    private void handleUserState(long chatId, String messageText, UserState state, String username) {
        switch (state) {
            case AWAITING_ADMIN_FULLNAME:
                handleAdminFullName(chatId, messageText, username);
                break;
            case AWAITING_PHONE:
                sendMessage(chatId, "Пожалуйста, используйте кнопку ниже чтобы поделиться номером телефона.");
                requestPhoneNumber(chatId);
                break;
            case ADD_PROPERTY_TITLE:
                handlePropertyTitle(chatId, messageText);
                break;
            case ADD_PROPERTY_DESCRIPTION:
                handlePropertyDescription(chatId, messageText);
                break;
            case ADD_PROPERTY_ADDRESS:
                handlePropertyAddress(chatId, messageText);
                break;
            case ADD_PROPERTY_PRICE:
                handlePropertyPrice(chatId, messageText);
                break;
            case ADD_PROPERTY_ROOMS:
                handlePropertyRooms(chatId, messageText);
                break;
            case ADD_PROPERTY_AREA:
                handlePropertyArea(chatId, messageText);
                break;
            case ADD_PROPERTY_TYPE:
                handlePropertyType(chatId, messageText);
                break;
            case AWAITING_BOOKING_START_DATE:
                handleBookingStartDate(chatId, messageText);
                break;
            case AWAITING_BOOKING_END_DATE:
                handleBookingEndDate(chatId, messageText);
                break;
            default:
                userStates.remove(chatId);
        }
    }

    private void handleBookingStartDate(long chatId, String startDate) {
        BookingData booking = bookingData.get(chatId);
        booking.startDate = startDate;
        userStates.put(chatId, UserState.AWAITING_BOOKING_END_DATE);

        sendMessage(chatId, "Введите дату окончания аренды в формате ДД.ММ.ГГГГ:\n" +
                "Пример: 25.12.2024");
    }

    private void handleBookingEndDate(long chatId, String endDate) {
        BookingData booking = bookingData.get(chatId);
        booking.endDate = endDate;

        System.out.println("🎯 Завершение процесса бронирования:");
        System.out.println("   Chat ID: " + chatId);
        System.out.println("   Property ID: " + booking.propertyId);
        System.out.println("   Start Date: " + booking.startDate);
        System.out.println("   End Date: " + booking.endDate);

        if (LeasingDB.addBooking(booking.propertyId, chatId, booking.startDate, booking.endDate)) {
            LeasingDB.updatePropertyStatus(booking.propertyId, "booked");

            LeasingDB.Property property = LeasingDB.getPropertyById(booking.propertyId);

            String successMessage = String.format("""
            ✅ Бронирование успешно оформлено!
            
            🏷️ Объект: %s
            📍 Адрес: %s
            🗓️ Период: с %s по %s
            💰 Стоимость: %.2f руб/мес
            
            С вами свяжется менеджер для подтверждения деталей.
            """, property.title, property.address, booking.startDate,
                    booking.endDate, property.price);

            sendMessageWithKeyboard(chatId, successMessage, getUserKeyboard(chatId));
            System.out.println("✅ Бронирование успешно сохранено в базу");
        } else {
            sendMessageWithKeyboard(chatId, "❌ Ошибка при оформлении бронирования.", getUserKeyboard(chatId));
            System.out.println("❌ Ошибка при сохранении бронирования в базу");
        }

        userStates.remove(chatId);
        bookingData.remove(chatId);
    }

    private void handleAdminFullName(long chatId, String fullName, String username) {
        if (LeasingDB.updateAdminFullName(chatId, fullName)) {
            sendMessage(chatId, "✅ Имя администратора успешно обновлено!\n\n" +
                    "Теперь вы можете использовать админ-панель: /admin");
        } else {
            sendMessage(chatId, "❌ Ошибка при обновлении имени.");
        }
        userStates.remove(chatId);
    }

    private void startAddProperty(long chatId) {
        if (!LeasingDB.isAdmin(chatId)) {
            sendMessage(chatId, "❌ У вас нет прав для добавления недвижимости.");
            return;
        }

        propertyData.put(chatId, new PropertyData());
        userStates.put(chatId, UserState.ADD_PROPERTY_TITLE);
        sendMessage(chatId, "🏠 Давайте добавим новую недвижимость!\n\n" +
                "Введите название объекта:\n" +
                "Пример: «3-комнатная квартира в центре»");
    }

    private void handlePropertyTitle(long chatId, String title) {
        propertyData.get(chatId).title = title;
        userStates.put(chatId, UserState.ADD_PROPERTY_DESCRIPTION);
        sendMessage(chatId, "📝 Введите описание объекта:\n" +
                "Пример: «Просторная квартира с евроремонтом, вид на парк»");
    }

    private void handlePropertyDescription(long chatId, String description) {
        propertyData.get(chatId).description = description;
        userStates.put(chatId, UserState.ADD_PROPERTY_ADDRESS);
        sendMessage(chatId, "📍 Введите адрес объекта:\n" +
                "Пример: «ул. Центральная, д. 15, кв. 42»");
    }


    private void handlePropertyAddress(long chatId, String address) {
        propertyData.get(chatId).address = address;
        userStates.put(chatId, UserState.ADD_PROPERTY_PRICE);
        sendMessage(chatId, "💰 Введите цену аренды в месяц (руб):\n" +
                "Пример: 45000");
    }

    private void handlePropertyPrice(long chatId, String priceText) {
        try {
            double price = Double.parseDouble(priceText);
            propertyData.get(chatId).price = price;
            userStates.put(chatId, UserState.ADD_PROPERTY_ROOMS);
            sendMessage(chatId, "🔢 Введите количество комнат:\n" +
                    "Пример: 3");
        } catch (NumberFormatException e) {
            sendMessage(chatId, "❌ Пожалуйста, введите корректную цену (только цифры):");
        }
    }



    private void handlePropertyRooms(long chatId, String roomsText) {
        try {
            int rooms = Integer.parseInt(roomsText);
            propertyData.get(chatId).rooms = rooms;
            userStates.put(chatId, UserState.ADD_PROPERTY_AREA);
            sendMessage(chatId, "📏 Введите площадь объекта (м²):\n" +
                    "Пример: 75.5");
        } catch (NumberFormatException e) {
            sendMessage(chatId, "❌ Пожалуйста, введите корректное количество комнат (целое число):");
        }
    }

    private void handlePropertyArea(long chatId, String areaText) {
        try {
            double area = Double.parseDouble(areaText);
            propertyData.get(chatId).area = area;
            userStates.put(chatId, UserState.ADD_PROPERTY_TYPE);

            ReplyKeyboardMarkup keyboard = new ReplyKeyboardMarkup();
            List<KeyboardRow> rows = new ArrayList<>();

            KeyboardRow row1 = new KeyboardRow();
            row1.add("Квартира");
            row1.add("Дом");

            KeyboardRow row2 = new KeyboardRow();
            row2.add("Апартаменты");
            row2.add("Коммерческая");

            rows.add(row1);
            rows.add(row2);

            keyboard.setKeyboard(rows);
            keyboard.setResizeKeyboard(true);

            SendMessage message = new SendMessage();
            message.setChatId(chatId);
            message.setText("🏘️ Выберите тип недвижимости:");
            message.setReplyMarkup(keyboard);

            execute(message);
        } catch (Exception e) {
            sendMessage(chatId, "❌ Пожалуйста, введите корректную площадь:");
        }
    }

    private void handlePropertyType(long chatId, String type) {
        PropertyData data = propertyData.get(chatId);
        data.type = type;

        if (LeasingDB.addProperty(chatId, data.title, data.description, data.address,
                data.price, data.rooms, data.area, data.type)) {

            String successMessage = String.format("""
                ✅ Недвижимость успешно добавлена!
                
                📋 Данные объекта:
                🏷️ Название: %s
                📝 Описание: %s
                📍 Адрес: %s
                💰 Цена: %.2f руб/мес
                🔢 Комнат: %d
                📏 Площадь: %.1f м²
                🏘️ Тип: %s
                """, data.title, data.description, data.address, data.price,
                    data.rooms, data.area, data.type);

            sendMessageWithKeyboard(chatId, successMessage, getAdminKeyboard());
        } else {
            sendMessage(chatId, "❌ Ошибка при добавлении недвижимости.");
        }

        userStates.remove(chatId);
        propertyData.remove(chatId);
    }

    private void sendWelcomeMessage(long chatId) {
        String welcomeText = """
            🏠 Добро пожаловать в Leasing Bot!
            
            Я помогу вам с арендой недвижимости.
            """;

        if (LeasingDB.isAdmin(chatId)) {
            sendMessageWithKeyboard(chatId, welcomeText + "\nВы вошли как администратор.", getAdminKeyboard());
        } else {
            sendMessageWithKeyboard(chatId, welcomeText, getUserKeyboard(chatId));
        }
    }

    private ReplyKeyboardMarkup getUserKeyboard(long chatId) {
        ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
        List<KeyboardRow> keyboard = new ArrayList<>();

        KeyboardRow row1 = new KeyboardRow();
        row1.add("🔍 Поиск недвижимости");
        row1.add("📋 Мои брони");

        KeyboardRow row2 = new KeyboardRow();
        if (LeasingDB.isAdmin(chatId)) {
            row2.add("⚙️ Админ-панель");
        }

        keyboard.add(row1);
        if (!row2.isEmpty()) {
            keyboard.add(row2);
        }

        keyboardMarkup.setKeyboard(keyboard);
        keyboardMarkup.setResizeKeyboard(true);
        return keyboardMarkup;
    }

    private void handleAdminPanel(long chatId) {
        if (!LeasingDB.isAdmin(chatId)) {
            sendMessage(chatId, "❌ У вас нет доступа к админ-панели.");
            return;
        }

        String adminText = """
            ⚙️ Панель администратора
            
            Выберите действие:
            """;

        sendMessageWithKeyboard(chatId, adminText, getAdminKeyboard());
    }

    private ReplyKeyboardMarkup getAdminKeyboard() {
        ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
        List<KeyboardRow> keyboard = new ArrayList<>();

        KeyboardRow row1 = new KeyboardRow();
        row1.add("📊 Статистика");
        row1.add("👥 Пользователи");

        KeyboardRow row2 = new KeyboardRow();
        row2.add("🏠 Добавить недвижимость");
        row2.add("⚙️ Управление админами");

        KeyboardRow row3 = new KeyboardRow();
        row3.add("🔙 Назад");

        keyboard.add(row1);
        keyboard.add(row2);
        keyboard.add(row3);

        keyboardMarkup.setKeyboard(keyboard);
        keyboardMarkup.setResizeKeyboard(true);
        return keyboardMarkup;
    }

    private void sendStatistics(long chatId) {
        if (!LeasingDB.isAdmin(chatId)) {
            sendMessage(chatId, "❌ Доступ запрещен.");
            return;
        }

        int usersCount = LeasingDB.getUsersCount();
        int usersWithPhoneCount = LeasingDB.getUsersWithPhoneCount();
        int adminsCount = LeasingDB.getAllAdminChatIds().size();
        int propertiesCount = LeasingDB.getPropertiesCount();
        int availablePropertiesCount = LeasingDB.getAvailablePropertiesCount();
        int bookingsCount = LeasingDB.getBookingsCount();

        String statsText = String.format("""
            📊 Статистика бота
            
            👥 Всего пользователей: %d
            📱 Пользователей с телефоном: %d
            ⚙️ Всего администраторов: %d
            🏠 Всего объектов недвижимости: %d
            ✅ Доступно для аренды: %d
            📝 Всего бронирований: %d
            
            Для управления используйте меню ниже:
            """, usersCount, usersWithPhoneCount, adminsCount,
                propertiesCount, availablePropertiesCount, bookingsCount);

        sendMessage(chatId, statsText);
    }

    private void sendUsersInfo(long chatId) {
        if (!LeasingDB.isAdmin(chatId)) {
            sendMessage(chatId, "❌ Доступ запрещен.");
            return;
        }

        int usersCount = LeasingDB.getUsersCount();
        int usersWithPhoneCount = LeasingDB.getUsersWithPhoneCount();

        String usersText = String.format("""
            👥 Информация о пользователях
            
            Всего зарегистрировано пользователей: %d
            Пользователей с номером телефона: %d
            Заполнение телефонов: %.1f%%
            
            Команды для управления:
            /addadmin [chat_id] - Добавить администратора
            /removeadmin [chat_id] - Удалить администратора
            
            Пример:
            /addadmin 123456789
            /removeadmin 987654321
            """, usersCount, usersWithPhoneCount,
                usersCount > 0 ? (usersWithPhoneCount * 100.0 / usersCount) : 0);

        sendMessage(chatId, usersText);
    }

    private void sendAdminManagement(long chatId) {
        if (!LeasingDB.isAdmin(chatId)) {
            sendMessage(chatId, "❌ Доступ запрещен.");
            return;
        }

        List<Long> adminChatIds = LeasingDB.getAllAdminChatIds();

        StringBuilder adminList = new StringBuilder("⚙️ Текущие администраторы:\n\n");
        for (Long adminChatId : adminChatIds) {
            adminList.append("• ID: ").append(adminChatId).append("\n");
        }

        adminList.append("\nКоманды для управления:\n");
        adminList.append("/addadmin [chat_id] - Добавить админа\n");
        adminList.append("/removeadmin [chat_id] - Удалить админа");

        sendMessage(chatId, adminList.toString());
    }

    private void handleAddAdmin(long chatId, String message, String inviterUsername) {
        if (!LeasingDB.isAdmin(chatId)) {
            sendMessage(chatId, "❌ У вас нет прав для добавления администраторов.");
            return;
        }

        try {
            long newAdminChatId = Long.parseLong(message.split(" ")[1]);
            String username = "user_" + newAdminChatId; // Временный username

            if (LeasingDB.addAdmin(newAdminChatId, username, "Требуется имя")) {
                userStates.put(newAdminChatId, UserState.AWAITING_ADMIN_FULLNAME);
                sendMessage(newAdminChatId, "👋 Вас добавили в качестве администратора!\n\n" +
                        "Пожалуйста, введите ваше полное имя для завершения регистрации:");

                sendMessage(chatId, "✅ Администратор успешно добавлен! " +
                        "Новый админ должен ввести свое полное имя в боте.");
            } else {
                sendMessage(chatId, "⚠️ Администратор уже существует или произошла ошибка.");
            }
        } catch (Exception e) {
            sendMessage(chatId, "❌ Неверный формат команды. Используйте: /addadmin [chat_id]");
        }
    }

    private void handleRemoveAdmin(long chatId, String message) {
        if (!LeasingDB.isAdmin(chatId)) {
            sendMessage(chatId, "❌ У вас нет прав для удаления администраторов.");
            return;
        }

        try {
            long adminChatIdToRemove = Long.parseLong(message.split(" ")[1]);
            if (LeasingDB.removeAdmin(adminChatIdToRemove)) {
                sendMessage(chatId, "✅ Администратор успешно удален!");
            } else {
                sendMessage(chatId, "❌ Администратор не найден.");
            }
        } catch (Exception e) {
            sendMessage(chatId, "❌ Неверный формат команды. Используйте: /removeadmin [chat_id]");
        }
    }

    private void sendDefaultMessage(long chatId) {
        sendMessage(chatId, "Используйте меню для навигации или /start для начала работы.");
    }

    private void sendMessage(long chatId, String text) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(text);

        try {
            execute(message);
        } catch (TelegramApiException e) {
            System.out.println("Ошибка отправки сообщения: " + e.getMessage());
        }
    }

    private void sendMessageWithKeyboard(long chatId, String text, ReplyKeyboardMarkup keyboard) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(text);
        message.setReplyMarkup(keyboard);

        try {
            execute(message);
        } catch (TelegramApiException e) {
            System.out.println("Ошибка отправки сообщения: " + e.getMessage());
        }
    }
}

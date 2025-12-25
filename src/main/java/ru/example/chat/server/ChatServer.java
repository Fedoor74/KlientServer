package ru.example.chat.server;

import ru.example.network.TCPConnection;
import ru.example.network.TCPConnectionListener;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class ChatServer implements TCPConnectionListener {

    private static final int PORT = 8189;
    private static final int MAX_HISTORY_SIZE = 100;
    private static final String COMMAND_PREFIX = "/";

    private final List<TCPConnection> connections = new CopyOnWriteArrayList<>();
    private final List<String> messageHistory = new ArrayList<>();
    private final Map<TCPConnection, String> nicknames = new HashMap<>();
    private final DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static void main(String[] args) {
        new ChatServer();
    }

    private ChatServer() {
        System.out.println("Сервер запускается...");
        System.out.println("Порт: " + PORT);
        System.out.println("Ожидание подключений...");

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            serverSocket.setReuseAddress(true);

            while (true) {
                try {
                    Socket socket = serverSocket.accept();
                    new TCPConnection(this, socket);
                } catch (IOException e) {
                    System.out.println("Ошибка при подключении: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Ошибка запуска сервера: " + e.getMessage(), e);
        }
    }

    @Override
    public synchronized void onConnectionReady(TCPConnection tcpConnection) {
        connections.add(tcpConnection);
        System.out.println("Клиент подключен: " + tcpConnection);

        // Запрашиваем никнейм
        tcpConnection.sendString("SERVER: Введите ваш никнейм:");
        tcpConnection.sendString("COMMAND:REQUEST_NICKNAME");
    }

    @Override
    public synchronized void onReceiveString(TCPConnection sender, String value) {
        String currentNickname = nicknames.get(sender);

        // Если у клиента ещё нет никнейма
        if (currentNickname == null) {
            handleNicknameRegistration(sender, value);
            return;
        }

        // Обработка команд
        if (value.startsWith(COMMAND_PREFIX)) {
            handleCommand(sender, value);
            return;
        }

        // Формируем сообщение с временем
        String time = LocalDateTime.now().format(timeFormatter);
        String formattedMessage = String.format("[%s] %s: %s", time, currentNickname, value);

        // Сохраняем в историю
        addToHistory(formattedMessage);

        // Рассылаем всем клиентам
        broadcastMessage(formattedMessage, sender);

        System.out.println(formattedMessage);
    }

    private void handleNicknameRegistration(TCPConnection connection, String nickname) {
        nickname = nickname.trim();

        // Проверка на валидность никнейма
        if (nickname.isEmpty() || nickname.length() > 20) {
            connection.sendString("SERVER: Никнейм должен быть от 1 до 20 символов");
            return;
        }

        // Проверка на уникальность
        if (nicknames.containsValue(nickname)) {
            connection.sendString("SERVER: Никнейм уже занят. Выберите другой:");
            return;
        }

        // Устанавливаем никнейм
        nicknames.put(connection, nickname);
        connection.setNickname(nickname);

        // Отправляем приветствие
        String welcomeMessage = String.format("SERVER: Добро пожаловать, %s! В чате %d пользователей.",
                nickname, connections.size());
        connection.sendString(welcomeMessage);

        // Отправляем историю сообщений
        sendHistory(connection);

        // Уведомляем всех о новом пользователе
        String joinMessage = String.format("SERVER: %s присоединился к чату", nickname);
        broadcastMessage(joinMessage, null);
        addToHistory(joinMessage);

        System.out.println("Пользователь зарегистрирован: " + nickname);
    }

    private void handleCommand(TCPConnection sender, String command) {
        String nickname = nicknames.get(sender);

        switch (command.toLowerCase()) {
            case "/users":
                sendUserList(sender);
                break;

            case "/help":
                sendHelp(sender);
                break;

            case "/exit":
                sender.sendString("COMMAND:DISCONNECT");
                break;

            case "/time":
                String time = LocalDateTime.now().format(timeFormatter);
                sender.sendString("SERVER: Текущее время: " + time);
                break;

            default:
                sender.sendString("SERVER: Неизвестная команда. Используйте /help для списка команд");
        }
    }

    private void sendUserList(TCPConnection recipient) {
        StringBuilder userList = new StringBuilder("SERVER: Пользователи онлайн (" + connections.size() + "):\n");
        for (TCPConnection conn : connections) {
            String nick = nicknames.get(conn);
            if (nick != null) {
                userList.append("• ").append(nick).append("\n");
            }
        }
        recipient.sendString(userList.toString());
    }

    private void sendHelp(TCPConnection recipient) {
        String help = """
            SERVER: Доступные команды:
            /users - список пользователей онлайн
            /time - текущее время
            /help - справка по командам
            /exit - выход из чата
            """;
        recipient.sendString(help);
    }

    private void sendHistory(TCPConnection connection) {
        if (!messageHistory.isEmpty()) {
            connection.sendString("SERVER: Последние сообщения:");
            for (String message : messageHistory) {
                connection.sendString(message);
            }
        }
    }

    private void addToHistory(String message) {
        if (messageHistory.size() >= MAX_HISTORY_SIZE) {
            messageHistory.remove(0);
        }
        messageHistory.add(message);
    }

    private void broadcastMessage(String message, TCPConnection exclude) {
        for (TCPConnection connection : connections) {
            if (connection != exclude && connection.isConnected()) {
                connection.sendString(message);
            }
        }
    }

    @Override
    public synchronized void onDisconnect(TCPConnection tcpConnection) {
        connections.remove(tcpConnection);
        String nickname = nicknames.remove(tcpConnection);

        if (nickname != null) {
            String leaveMessage = String.format("SERVER: %s покинул чат", nickname);
            broadcastMessage(leaveMessage, null);
            addToHistory(leaveMessage);
            System.out.println("Пользователь отключился: " + nickname);
        } else {
            System.out.println("Клиент отключился: " + tcpConnection);
        }
    }

    @Override
    public void onException(TCPConnection tcpConnection, IOException e) {
        System.out.println("Ошибка TCP соединения: " + e.getMessage());
    }
}
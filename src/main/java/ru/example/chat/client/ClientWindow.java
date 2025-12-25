package ru.example.chat.client;

import ru.example.network.TCPConnection;
import ru.example.network.TCPConnectionListener;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;

public class ClientWindow extends JFrame implements TCPConnectionListener {

    private static final String DEFAULT_IP = "localhost";
    private static final int PORT = 8189;
    private static final int WIDTH = 800;
    private static final int HEIGHT = 600;

    private TCPConnection connection;
    private String nickname;
    private boolean nicknameSet = false;

    // компоненты GUI
    private final JTextArea chatArea = new JTextArea();
    private final JTextField inputField = new JTextField();
    private final JTextField nicknameField = new JTextField("Гость");
    private final JButton connectButton = new JButton("Подключиться");
    private final JButton disconnectButton = new JButton("Отключиться");
    private final JLabel statusLabel = new JLabel("Не подключено");
    private final JList<String> userList = new JList<>();
    private final DefaultListModel<String> userListModel = new DefaultListModel<>();

    public static void main(String[] args) {
        SwingUtilities.invokeLater(ClientWindow::new);
    }

    private ClientWindow() {
        setTitle("Многопользовательский чат");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setSize(WIDTH, HEIGHT);
        setLocationRelativeTo(null);

        initUI();
        setVisible(true);

        //автоподключение к localhost
        autoConnect();
    }

    private void initUI() {
        //панель подключения
        JPanel connectionPanel = new JPanel(new BorderLayout(5, 5));
        connectionPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        JPanel nicknamePanel = new JPanel(new BorderLayout(5, 5));
        nicknamePanel.add(new JLabel("Никнейм:"), BorderLayout.WEST);
        nicknamePanel.add(nicknameField, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new GridLayout(1, 2, 5, 5));
        buttonPanel.add(connectButton);
        buttonPanel.add(disconnectButton);
        disconnectButton.setEnabled(false);

        connectionPanel.add(nicknamePanel, BorderLayout.CENTER);
        connectionPanel.add(buttonPanel, BorderLayout.EAST);
        connectionPanel.add(statusLabel, BorderLayout.SOUTH);

        //область чата
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        JScrollPane chatScrollPane = new JScrollPane(chatArea);

        //список пользователей
        userList.setModel(userListModel);
        userList.setFixedCellWidth(150);
        JScrollPane userScrollPane = new JScrollPane(userList);
        userScrollPane.setBorder(BorderFactory.createTitledBorder("Пользователи онлайн"));

        //поле ввода
        inputField.setEnabled(false);

        //создаем разделенный интерфейс
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, chatScrollPane, userScrollPane);
        splitPane.setDividerLocation(WIDTH - 200);

        //размещение
        setLayout(new BorderLayout());
        add(connectionPanel, BorderLayout.NORTH);
        add(splitPane, BorderLayout.CENTER);
        add(inputField, BorderLayout.SOUTH);

        //лбработчики событий
        connectButton.addActionListener(e -> connectToServer());
        disconnectButton.addActionListener(e -> disconnectFromServer());

        inputField.addActionListener(e -> sendMessage());

        nicknameField.addActionListener(e -> {
            if (connection != null && connection.isConnected()) {
                // Можно добавить смену никнейма
            }
        });

        //горячие клавиши
        InputMap inputMap = inputField.getInputMap(JComponent.WHEN_FOCUSED);
        ActionMap actionMap = inputField.getActionMap();

        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send");
        actionMap.put("send", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                sendMessage();
            }
        });

        //обработка закрытия окна
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                disconnectFromServer();
            }
        });
    }

    private void autoConnect() {
        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                connectToServer();
                return null;
            }
        };
        worker.execute();
    }

    private void connectToServer() {
        if (connection != null && connection.isConnected()) {
            showMessage("Уже подключено к серверу");
            return;
        }

        try {
            String ip = DEFAULT_IP;
            connection = new TCPConnection(this, ip, PORT);
            connectButton.setEnabled(false);
            disconnectButton.setEnabled(true);
            inputField.setEnabled(true);
            statusLabel.setText("Подключение...");
            statusLabel.setForeground(Color.ORANGE);
        } catch (IOException e) {
            showMessage("Ошибка подключения: " + e.getMessage());
            statusLabel.setText("Ошибка подключения");
            statusLabel.setForeground(Color.RED);
        }
    }

    private void disconnectFromServer() {
        if (connection != null) {
            connection.sendString("/exit");
            connection.disconnect();
            connection = null;
        }

        connectButton.setEnabled(true);
        disconnectButton.setEnabled(false);
        inputField.setEnabled(false);
        nicknameSet = false;
        userListModel.clear();
        statusLabel.setText("Не подключено");
        statusLabel.setForeground(Color.BLACK);
    }

    private void sendMessage() {
        String text = inputField.getText().trim();
        if (text.isEmpty() || connection == null || !connection.isConnected()) {
            return;
        }

        // если никнейм ещё не установлен, используем введенный текст как никнейм
        if (!nicknameSet && nickname == null) {
            nickname = text;
            connection.sendString(text);
            inputField.setText("");
            return;
        }

        connection.sendString(text);
        inputField.setText("");

        //локальный вывод своих сообщений
        if (!text.startsWith("/")) {
            appendToChat("Я: " + text);
        }
    }

    private void showMessage(String message) {
        JOptionPane.showMessageDialog(this, message, "Сообщение", JOptionPane.INFORMATION_MESSAGE);
    }

    private void appendToChat(String message) {
        SwingUtilities.invokeLater(() -> {
            chatArea.append(message + "\n");
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        });
    }

    // Реализация TCPConnectionListener
    @Override
    public void onConnectionReady(TCPConnection tcpConnection) {
        SwingUtilities.invokeLater(() -> {
            statusLabel.setText("Подключено");
            statusLabel.setForeground(Color.GREEN);
            appendToChat("=== Подключено к серверу ===");
        });
    }

    @Override
    public void onReceiveString(TCPConnection tcpConnection, String value) {
        SwingUtilities.invokeLater(() -> {
            // Обработка специальных команд от сервера
            if (value.startsWith("COMMAND:")) {
                String command = value.substring(8);
                switch (command) {
                    case "REQUEST_NICKNAME":
                        nicknameSet = false;
                        appendToChat("Введите ваш никнейм:");
                        break;

                    case "DISCONNECT":
                        disconnectFromServer();
                        break;
                }
                return;
            }

            // Обработка списка пользователей (простейший парсинг)
            if (value.contains("Пользователи онлайн")) {
                // Здесь можно парсить список пользователей
                return;
            }

            appendToChat(value);
        });
    }

    @Override
    public void onDisconnect(TCPConnection tcpConnection) {
        SwingUtilities.invokeLater(() -> {
            appendToChat("=== Отключено от сервера ===");
            connectButton.setEnabled(true);
            disconnectButton.setEnabled(false);
            inputField.setEnabled(false);
            statusLabel.setText("Не подключено");
            statusLabel.setForeground(Color.BLACK);
            nicknameSet = false;
            nickname = null;
        });
    }

    @Override
    public void onException(TCPConnection tcpConnection, IOException e) {
        SwingUtilities.invokeLater(() -> {
            appendToChat("Ошибка соединения: " + e.getMessage());
            statusLabel.setText("Ошибка соединения");
            statusLabel.setForeground(Color.RED);
        });
    }
}
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Класс для представления финансовой операции
class Transaction {
    private int id;
    private LocalDate date;
    private String category;
    private String description;
    private double amount;
    private boolean isIncome;

    public Transaction(int id, LocalDate date, String category, String description,
                       double amount, boolean isIncome) {
        this.id = id;
        this.date = date;
        this.category = category;
        this.description = description;
        this.amount = amount;
        this.isIncome = isIncome;
    }

    // Конструктор без ID
    public Transaction(LocalDate date, String category, String description,
                       double amount, boolean isIncome) {
        this(-1, date, category, description, amount, isIncome);
    }

    // Геттеры
    public int getId() { return id; }
    public LocalDate getDate() { return date; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public double getAmount() { return amount; }
    public boolean isIncome() { return isIncome; }

    @Override
    public String toString() {
        return String.format("%s | %-15s | %-20s | %10.2f | %s",
                date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                category,
                description,
                amount,
                isIncome ? "Доход" : "Расход");
    }
}

// Простой менеджер базы данных для бюджета
class BudgetDBManager {
    private static final String URL = "jdbc:sqlite:plan.db"; // Изменено на относительный путь
    private Connection connection;
    private boolean isConnected = false;

    public BudgetDBManager() {
        try {
            // Регистрируем драйвер
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection(URL);
            isConnected = true;
            createBudgetTables();
            System.out.println("Подключение к базе данных успешно: " + URL);
        } catch (ClassNotFoundException e) {
            System.err.println("SQLite JDBC драйвер не найден!");
            System.err.println("Скачайте sqlite-jdbc-3.45.1.0.jar и добавьте в classpath");
            JOptionPane.showMessageDialog(null,
                    "SQLite JDBC драйвер не найден!\n" +
                            "Добавьте sqlite-jdbc.jar в classpath или используйте Maven/Gradle.",
                    "Ошибка подключения", JOptionPane.ERROR_MESSAGE);
        } catch (SQLException e) {
            System.err.println("Ошибка подключения к базе данных: " + e.getMessage());
            JOptionPane.showMessageDialog(null,
                    "Ошибка подключения к базе данных: " + e.getMessage(),
                    "Ошибка подключения", JOptionPane.ERROR_MESSAGE);
        }
    }

    public boolean isConnected() {
        return isConnected && connection != null;
    }

    private void createBudgetTables() throws SQLException {
        if (connection == null) return;

        // Создаем таблицу транзакций бюджета
        String createTransactionsTable = """
            CREATE TABLE IF NOT EXISTS budget_transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date DATE NOT NULL,
                category VARCHAR(50) NOT NULL,
                description VARCHAR(255),
                amount DECIMAL(10, 2) NOT NULL,
                is_income BOOLEAN NOT NULL,
                created_date DATETIME DEFAULT CURRENT_TIMESTAMP
            )
            """;

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(createTransactionsTable);
            System.out.println("Таблица budget_transactions создана/проверена");
        }
    }

    // Методы для работы с транзакциями
    public void addTransaction(Transaction transaction) throws SQLException {
        if (connection == null) {
            throw new SQLException("Нет подключения к базе данных");
        }

        String query = """
            INSERT INTO budget_transactions (date, category, description, amount, is_income)
            VALUES (?, ?, ?, ?, ?)
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(query)) {
            pstmt.setDate(1, Date.valueOf(transaction.getDate()));
            pstmt.setString(2, transaction.getCategory());
            pstmt.setString(3, transaction.getDescription());
            pstmt.setDouble(4, transaction.getAmount());
            pstmt.setBoolean(5, transaction.isIncome());
            pstmt.executeUpdate();
        }
    }

    public List<Transaction> getAllTransactions() throws SQLException {
        if (connection == null) {
            throw new SQLException("Нет подключения к базе данных");
        }

        List<Transaction> transactions = new ArrayList<>();
        String query = "SELECT * FROM budget_transactions ORDER BY date DESC";

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {

            while (rs.next()) {
                Transaction transaction = new Transaction(
                        rs.getInt("id"),
                        rs.getDate("date").toLocalDate(),
                        rs.getString("category"),
                        rs.getString("description"),
                        rs.getDouble("amount"),
                        rs.getBoolean("is_income")
                );
                transactions.add(transaction);
            }
        }
        return transactions;
    }

    public void deleteTransaction(int id) throws SQLException {
        if (connection == null) {
            throw new SQLException("Нет подключения к базе данных");
        }

        String query = "DELETE FROM budget_transactions WHERE id = ?";

        try (PreparedStatement pstmt = connection.prepareStatement(query)) {
            pstmt.setInt(1, id);
            pstmt.executeUpdate();
        }
    }

    public List<Transaction> getFilteredTransactions(LocalDate startDate,
                                                     LocalDate endDate,
                                                     boolean showIncome,
                                                     boolean showExpense) throws SQLException {
        if (connection == null) {
            throw new SQLException("Нет подключения к базе данных");
        }

        List<Transaction> transactions = new ArrayList<>();
        StringBuilder queryBuilder = new StringBuilder(
                "SELECT * FROM budget_transactions WHERE date BETWEEN ? AND ?"
        );

        if (!showIncome || !showExpense) {
            queryBuilder.append(" AND (");
            List<String> conditions = new ArrayList<>();
            if (showIncome) conditions.add("is_income = 1");
            if (showExpense) conditions.add("is_income = 0");
            queryBuilder.append(String.join(" OR ", conditions));
            queryBuilder.append(")");
        }

        queryBuilder.append(" ORDER BY date DESC");

        try (PreparedStatement pstmt = connection.prepareStatement(queryBuilder.toString())) {
            pstmt.setDate(1, Date.valueOf(startDate));
            pstmt.setDate(2, Date.valueOf(endDate));

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Transaction transaction = new Transaction(
                            rs.getInt("id"),
                            rs.getDate("date").toLocalDate(),
                            rs.getString("category"),
                            rs.getString("description"),
                            rs.getDouble("amount"),
                            rs.getBoolean("is_income")
                    );
                    transactions.add(transaction);
                }
            }
        }
        return transactions;
    }

    // Методы для статистики
    public double getTotalIncome() throws SQLException {
        if (connection == null) {
            throw new SQLException("Нет подключения к базе данных");
        }

        String query = "SELECT COALESCE(SUM(amount), 0) FROM budget_transactions WHERE is_income = 1";

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    public double getTotalExpense() throws SQLException {
        if (connection == null) {
            throw new SQLException("Нет подключения к базе данных");
        }

        String query = "SELECT COALESCE(SUM(amount), 0) FROM budget_transactions WHERE is_income = 0";

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    public Map<String, Double> getCategorySummary(boolean isIncome) throws SQLException {
        if (connection == null) {
            throw new SQLException("Нет подключения к базе данных");
        }

        Map<String, Double> summary = new HashMap<>();
        String query = """
            SELECT category, SUM(amount) as total 
            FROM budget_transactions 
            WHERE is_income = ? 
            GROUP BY category
            ORDER BY total DESC
            """;

        try (PreparedStatement pstmt = connection.prepareStatement(query)) {
            pstmt.setBoolean(1, isIncome);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    summary.put(rs.getString("category"), rs.getDouble("total"));
                }
            }
        }
        return summary;
    }

    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                System.out.println("Соединение с базой данных закрыто");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}

// Главный класс приложения
public class BudgetPlannerApp extends JFrame {
    private List<Transaction> transactions;
    private BudgetDBManager dbManager;
    private JTable transactionTable;
    private DefaultTableModel tableModel;
    private JLabel balanceLabel;
    private JLabel incomeLabel;
    private JLabel expenseLabel;
    private JLabel statusLabel;
    private double totalIncome = 0;
    private double totalExpense = 0;
    private double balance = 0;

    // Категории по умолчанию
    private String[] incomeCategories = {"Зарплата", "Фриланс", "Инвестиции", "Подарки", "Другое"};
    private String[] expenseCategories = {"Продукты", "Транспорт", "Жилье", "Развлечения",
            "Одежда", "Здоровье", "Образование", "Спорт", "Другое"};

    public BudgetPlannerApp() {
        // Инициализация базы данных
        dbManager = new BudgetDBManager();
        transactions = new ArrayList<>();

        initUI();

        if (dbManager.isConnected()) {
            loadTransactionsFromDB();
            updateStatistics();
            statusLabel.setText("Подключено к базе данных");
            statusLabel.setForeground(Color.GREEN);
        } else {
            statusLabel.setText("Нет подключения к базе данных");
            statusLabel.setForeground(Color.RED);
            JOptionPane.showMessageDialog(this,
                    "Приложение работает без базы данных.\n" +
                            "Данные будут сохранены только в памяти.\n" +
                            "Для использования базы данных добавьте sqlite-jdbc.jar в classpath.",
                    "Внимание", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void initUI() {
        setTitle("Планировщик бюджета");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        // Создаем панель статуса
        JPanel statusPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        statusLabel = new JLabel("Подключение...");
        statusPanel.add(statusLabel);

        // Создаем панель статистики
        JPanel statsPanel = createStatsPanel();

        // Объединяем панели
        JPanel northPanel = new JPanel(new BorderLayout());
        northPanel.add(statusPanel, BorderLayout.NORTH);
        northPanel.add(statsPanel, BorderLayout.CENTER);

        add(northPanel, BorderLayout.NORTH);

        // Создаем таблицу транзакций
        JPanel tablePanel = createTablePanel();
        add(tablePanel, BorderLayout.CENTER);

        // Создаем панель управления
        JPanel controlPanel = createControlPanel();
        add(controlPanel, BorderLayout.SOUTH);

        setSize(900, 600);
        setLocationRelativeTo(null);

        // Обработчик закрытия окна
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent windowEvent) {
                if (dbManager != null) {
                    dbManager.close();
                }
            }
        });
    }

    private JPanel createStatsPanel() {
        JPanel panel = new JPanel(new GridLayout(1, 3, 10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        balanceLabel = new JLabel("Баланс: 0.00 ₽", SwingConstants.CENTER);
        incomeLabel = new JLabel("Доходы: 0.00 ₽", SwingConstants.CENTER);
        expenseLabel = new JLabel("Расходы: 0.00 ₽", SwingConstants.CENTER);

        balanceLabel.setFont(new Font("Arial", Font.BOLD, 16));
        incomeLabel.setFont(new Font("Arial", Font.PLAIN, 14));
        expenseLabel.setFont(new Font("Arial", Font.PLAIN, 14));

        balanceLabel.setOpaque(true);
        incomeLabel.setOpaque(true);
        expenseLabel.setOpaque(true);

        balanceLabel.setBackground(new Color(220, 255, 220));
        incomeLabel.setBackground(new Color(220, 255, 220));
        expenseLabel.setBackground(new Color(255, 220, 220));

        balanceLabel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
        incomeLabel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));
        expenseLabel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));

        panel.add(incomeLabel);
        panel.add(balanceLabel);
        panel.add(expenseLabel);

        return panel;
    }

    private JPanel createTablePanel() {
        JPanel panel = new JPanel(new BorderLayout());

        String[] columns = {"ID", "Дата", "Категория", "Описание", "Сумма", "Тип"};
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        transactionTable = new JTable(tableModel);
        transactionTable.setRowHeight(25);
        transactionTable.getColumnModel().getColumn(0).setPreferredWidth(50);
        transactionTable.getColumnModel().getColumn(1).setPreferredWidth(100);
        transactionTable.getColumnModel().getColumn(2).setPreferredWidth(150);
        transactionTable.getColumnModel().getColumn(3).setPreferredWidth(250);
        transactionTable.getColumnModel().getColumn(4).setPreferredWidth(100);
        transactionTable.getColumnModel().getColumn(5).setPreferredWidth(100);

        // Скрываем колонку ID
        transactionTable.removeColumn(transactionTable.getColumnModel().getColumn(0));

        JScrollPane scrollPane = new JScrollPane(transactionTable);
        panel.add(scrollPane, BorderLayout.CENTER);

        return panel;
    }

    private JPanel createControlPanel() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 10));

        JButton addIncomeBtn = new JButton("Добавить доход");
        JButton addExpenseBtn = new JButton("Добавить расход");
        JButton deleteBtn = new JButton("Удалить");
        JButton analyzeBtn = new JButton("Анализ");
        JButton filterBtn = new JButton("Фильтр");
        JButton refreshBtn = new JButton("Обновить");

        addIncomeBtn.addActionListener(this::addIncome);
        addExpenseBtn.addActionListener(this::addExpense);
        deleteBtn.addActionListener(this::deleteTransaction);
        analyzeBtn.addActionListener(this::showAnalysis);
        filterBtn.addActionListener(this::filterTransactions);
        refreshBtn.addActionListener(e -> refreshData());

        panel.add(addIncomeBtn);
        panel.add(addExpenseBtn);
        panel.add(deleteBtn);
        panel.add(filterBtn);
        panel.add(analyzeBtn);
        panel.add(refreshBtn);

        return panel;
    }

    private void loadTransactionsFromDB() {
        if (!dbManager.isConnected()) {
            return;
        }

        try {
            transactions = dbManager.getAllTransactions();
            refreshTable();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this,
                    "Ошибка загрузки данных: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void refreshTable() {
        tableModel.setRowCount(0);
        for (Transaction t : transactions) {
            Object[] row = {
                    t.getId(),
                    t.getDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                    t.getCategory(),
                    t.getDescription(),
                    String.format("%.2f ₽", t.getAmount()),
                    t.isIncome() ? "Доход" : "Расход"
            };
            tableModel.addRow(row);
        }
    }

    private void addIncome(ActionEvent e) {
        showTransactionDialog(true);
    }

    private void addExpense(ActionEvent e) {
        showTransactionDialog(false);
    }

    private void showTransactionDialog(boolean isIncome) {
        JDialog dialog = new JDialog(this, isIncome ? "Добавить доход" : "Добавить расход", true);
        dialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField dateField = new JTextField(LocalDate.now().format(
                DateTimeFormatter.ofPattern("dd.MM.yyyy")), 15);

        JComboBox<String> categoryCombo = new JComboBox<>(
                isIncome ? incomeCategories : expenseCategories);
        JTextField descriptionField = new JTextField(20);
        JTextField amountField = new JTextField(10);

        gbc.gridx = 0; gbc.gridy = 0;
        dialog.add(new JLabel("Дата (дд.мм.гггг):"), gbc);
        gbc.gridx = 1;
        dialog.add(dateField, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        dialog.add(new JLabel("Категория:"), gbc);
        gbc.gridx = 1;
        dialog.add(categoryCombo, gbc);

        gbc.gridx = 0; gbc.gridy = 2;
        dialog.add(new JLabel("Описание:"), gbc);
        gbc.gridx = 1;
        dialog.add(descriptionField, gbc);

        gbc.gridx = 0; gbc.gridy = 3;
        dialog.add(new JLabel("Сумма:"), gbc);
        gbc.gridx = 1;
        dialog.add(amountField, gbc);

        JButton saveBtn = new JButton("Сохранить");
        JButton cancelBtn = new JButton("Отмена");

        gbc.gridx = 0; gbc.gridy = 4; gbc.gridwidth = 2;
        JPanel buttonPanel = new JPanel();
        buttonPanel.add(saveBtn);
        buttonPanel.add(cancelBtn);
        dialog.add(buttonPanel, gbc);

        saveBtn.addActionListener(e -> {
            try {
                LocalDate date = LocalDate.parse(dateField.getText(),
                        DateTimeFormatter.ofPattern("dd.MM.yyyy"));
                String category = (String) categoryCombo.getSelectedItem();
                String description = descriptionField.getText();
                double amount = Double.parseDouble(amountField.getText());

                if (amount <= 0) {
                    JOptionPane.showMessageDialog(dialog, "Сумма должна быть положительной!");
                    return;
                }

                Transaction transaction = new Transaction(date, category,
                        description, amount, isIncome);

                if (dbManager.isConnected()) {
                    try {
                        dbManager.addTransaction(transaction);
                    } catch (SQLException ex) {
                        JOptionPane.showMessageDialog(dialog,
                                "Ошибка сохранения в БД: " + ex.getMessage());
                    }
                }

                // Добавляем в память даже без БД
                transactions.add(transaction);
                refreshTable();
                updateStatistics();

                dialog.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dialog,
                        "Ошибка в данных! Проверьте правильность ввода.\n" + ex.getMessage());
            }
        });

        cancelBtn.addActionListener(e -> dialog.dispose());

        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void deleteTransaction(ActionEvent e) {
        int selectedRow = transactionTable.getSelectedRow();
        if (selectedRow >= 0) {
            int transactionId = (int) tableModel.getValueAt(selectedRow, 0);

            int confirm = JOptionPane.showConfirmDialog(this,
                    "Удалить выбранную транзакцию?", "Подтверждение",
                    JOptionPane.YES_NO_OPTION);

            if (confirm == JOptionPane.YES_OPTION) {
                try {
                    if (dbManager.isConnected()) {
                        dbManager.deleteTransaction(transactionId);
                    }

                    // Удаляем из памяти
                    transactions.removeIf(t -> t.getId() == transactionId);
                    refreshTable();
                    updateStatistics();

                } catch (SQLException ex) {
                    JOptionPane.showMessageDialog(this,
                            "Ошибка удаления: " + ex.getMessage());
                }
            }
        } else {
            JOptionPane.showMessageDialog(this, "Выберите транзакцию для удаления!");
        }
    }

    private void filterTransactions(ActionEvent e) {
        if (!dbManager.isConnected()) {
            JOptionPane.showMessageDialog(this,
                    "Фильтрация доступна только при подключении к базе данных");
            return;
        }

        JDialog dialog = new JDialog(this, "Фильтр транзакций", true);
        dialog.setLayout(new GridLayout(5, 2, 10, 10));
        dialog.setSize(400, 200);

        JCheckBox incomeCheck = new JCheckBox("Доходы", true);
        JCheckBox expenseCheck = new JCheckBox("Расходы", true);

        LocalDate today = LocalDate.now();
        LocalDate firstDayOfMonth = today.withDayOfMonth(1);
        LocalDate lastDayOfMonth = today.withDayOfMonth(today.lengthOfMonth());

        JTextField startDateField = new JTextField(
                firstDayOfMonth.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")), 10);
        JTextField endDateField = new JTextField(
                lastDayOfMonth.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")), 10);

        dialog.add(new JLabel("Тип транзакций:"));
        JPanel typePanel = new JPanel();
        typePanel.add(incomeCheck);
        typePanel.add(expenseCheck);
        dialog.add(typePanel);

        dialog.add(new JLabel("С даты:"));
        dialog.add(startDateField);

        dialog.add(new JLabel("По дату:"));
        dialog.add(endDateField);

        JButton applyBtn = new JButton("Применить фильтр");
        JButton clearBtn = new JButton("Сбросить фильтр");

        dialog.add(applyBtn);
        dialog.add(clearBtn);

        applyBtn.addActionListener(ev -> {
            try {
                LocalDate startDate = LocalDate.parse(startDateField.getText(),
                        DateTimeFormatter.ofPattern("dd.MM.yyyy"));
                LocalDate endDate = LocalDate.parse(endDateField.getText(),
                        DateTimeFormatter.ofPattern("dd.MM.yyyy"));

                List<Transaction> filtered = dbManager.getFilteredTransactions(
                        startDate, endDate, incomeCheck.isSelected(), expenseCheck.isSelected());

                transactions = filtered;
                refreshTable();
                updateStatistics();
                dialog.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dialog,
                        "Ошибка в формате даты! Используйте формат дд.мм.гггг");
            }
        });

        clearBtn.addActionListener(ev -> {
            refreshData();
            dialog.dispose();
        });

        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void showAnalysis(ActionEvent e) {
        if (!dbManager.isConnected()) {
            // Локальный анализ без БД
            StringBuilder analysis = new StringBuilder();
            analysis.append("=== АНАЛИЗ БЮДЖЕТА (Локальный) ===\n\n");
            analysis.append(String.format("Общий баланс: %.2f ₽\n", balance));
            analysis.append(String.format("Всего доходов: %.2f ₽\n", totalIncome));
            analysis.append(String.format("Всего расходов: %.2f ₽\n\n", totalExpense));

            // Локальная статистика по категориям
            Map<String, Double> incomeByCategory = new HashMap<>();
            Map<String, Double> expenseByCategory = new HashMap<>();

            for (Transaction t : transactions) {
                if (t.isIncome()) {
                    incomeByCategory.put(t.getCategory(),
                            incomeByCategory.getOrDefault(t.getCategory(), 0.0) + t.getAmount());
                } else {
                    expenseByCategory.put(t.getCategory(),
                            expenseByCategory.getOrDefault(t.getCategory(), 0.0) + t.getAmount());
                }
            }

            analysis.append("ДОХОДЫ по категориям:\n");
            analysis.append("-------------------\n");
            for (Map.Entry<String, Double> entry : incomeByCategory.entrySet()) {
                analysis.append(String.format("  %-20s: %10.2f ₽ (%6.1f%%)\n",
                        entry.getKey(), entry.getValue(),
                        totalIncome > 0 ? (entry.getValue() / totalIncome * 100) : 0));
            }

            analysis.append("\nРАСХОДЫ по категориям:\n");
            analysis.append("--------------------\n");
            for (Map.Entry<String, Double> entry : expenseByCategory.entrySet()) {
                analysis.append(String.format("  %-20s: %10.2f ₽ (%6.1f%%)\n",
                        entry.getKey(), entry.getValue(),
                        totalExpense > 0 ? (entry.getValue() / totalExpense * 100) : 0));
            }

            JTextArea textArea = new JTextArea(analysis.toString(), 25, 60);
            textArea.setEditable(false);
            textArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
            JScrollPane scrollPane = new JScrollPane(textArea);

            JOptionPane.showMessageDialog(this, scrollPane, "Анализ бюджета (Локальный)",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        try {
            Map<String, Double> incomeByCategory = dbManager.getCategorySummary(true);
            Map<String, Double> expenseByCategory = dbManager.getCategorySummary(false);

            StringBuilder analysis = new StringBuilder();
            analysis.append("=== АНАЛИЗ БЮДЖЕТА ===\n\n");
            analysis.append(String.format("Общий баланс: %.2f ₽\n", balance));
            analysis.append(String.format("Всего доходов: %.2f ₽\n", totalIncome));
            analysis.append(String.format("Всего расходов: %.2f ₽\n\n", totalExpense));

            analysis.append("ДОХОДЫ по категориям:\n");
            analysis.append("-------------------\n");
            for (Map.Entry<String, Double> entry : incomeByCategory.entrySet()) {
                analysis.append(String.format("  %-20s: %10.2f ₽ (%6.1f%%)\n",
                        entry.getKey(), entry.getValue(),
                        totalIncome > 0 ? (entry.getValue() / totalIncome * 100) : 0));
            }

            analysis.append("\nРАСХОДЫ по категориям:\n");
            analysis.append("--------------------\n");
            for (Map.Entry<String, Double> entry : expenseByCategory.entrySet()) {
                analysis.append(String.format("  %-20s: %10.2f ₽ (%6.1f%%)\n",
                        entry.getKey(), entry.getValue(),
                        totalExpense > 0 ? (entry.getValue() / totalExpense * 100) : 0));
            }

            JTextArea textArea = new JTextArea(analysis.toString(), 25, 60);
            textArea.setEditable(false);
            textArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
            JScrollPane scrollPane = new JScrollPane(textArea);

            JOptionPane.showMessageDialog(this, scrollPane, "Анализ бюджета",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this,
                    "Ошибка получения статистики: " + ex.getMessage());
        }
    }

    private void refreshData() {
        if (dbManager.isConnected()) {
            loadTransactionsFromDB();
        }
        updateStatistics();
    }

    private void updateStatistics() {
        // Локальный расчет статистики
        totalIncome = 0;
        totalExpense = 0;

        for (Transaction t : transactions) {
            if (t.isIncome()) {
                totalIncome += t.getAmount();
            } else {
                totalExpense += t.getAmount();
            }
        }

        balance = totalIncome - totalExpense;

        balanceLabel.setText(String.format("Баланс: %.2f ₽", balance));
        incomeLabel.setText(String.format("Доходы: %.2f ₽", totalIncome));
        expenseLabel.setText(String.format("Расходы: %.2f ₽", totalExpense));

        // Изменяем цвет баланса
        if (balance >= 0) {
            balanceLabel.setBackground(new Color(220, 255, 220));
        } else {
            balanceLabel.setBackground(new Color(255, 220, 220));
        }
    }

    public static void main(String[] args) {
        // Проверяем наличие драйвера
        try {
            Class.forName("org.sqlite.JDBC");
            System.out.println("SQLite JDBC драйвер найден");
        } catch (ClassNotFoundException e) {
            System.err.println("SQLite JDBC драйвер не найден в classpath!");
            System.err.println("Для работы с базой данных добавьте sqlite-jdbc.jar в classpath");
        }

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception e) {
                e.printStackTrace();
            }

            BudgetPlannerApp app = new BudgetPlannerApp();
            app.setVisible(true);
        });
    }
}
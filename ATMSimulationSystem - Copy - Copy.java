import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * ATM Simulation System - complete project in ONE file.
 * Core Java + Swing GUI + OOP + ArrayList + File Handling (Serialization).
 *
 * Compile : javac ATMSimulationSystem.java
 * Run     : java ATMSimulationSystem
 */
public class ATMSimulationSystem {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            JFrame frame = new JFrame("ATM Simulation System");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(new AtmPanel(new Bank("atm_accounts_12digit.ser")));
            frame.setSize(960, 640);
            frame.setMinimumSize(new Dimension(860, 600));
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}

/* ======================================================================
 *  EXCEPTION
 * ====================================================================== */
class ATMException extends Exception {
    private static final long serialVersionUID = 2L;

    ATMException(String message) {
        super(message);
    }
}

/* ======================================================================
 *  MODEL: Transaction, Account (abstract), SavingsAccount, CurrentAccount
 * ====================================================================== */
class Transaction implements Serializable {
    private static final long serialVersionUID = 2L;

    private final Date date = new Date();
    private final String type;
    private final String details;
    private final double amount;
    private final double balanceAfter;
    private final boolean credit;

    Transaction(String type, String details, double amount, double balanceAfter, boolean credit) {
        this.type = type;
        this.details = details;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.credit = credit;
    }

    @Override
    public String toString() {
        String when = new SimpleDateFormat("dd-MM-yyyy HH:mm").format(date);
        String what = details.isEmpty() ? type : type + " " + details;
        String amt = (credit ? "+ " : "- ") + String.format("%,.2f", amount);
        return String.format("%-17s %-30s %14s %14s", when, what, amt, String.format("%,.2f", balanceAfter));
    }
}

abstract class Account implements Serializable {
    private static final long serialVersionUID = 2L;

    private final long accountNumber;
    private final String holderName;
    private String pinHash;
    private double balance;
    private final ArrayList<Transaction> transactions = new ArrayList<>();

    Account(long accountNumber, String holderName, String pinHash, double openingBalance) {
        this.accountNumber = accountNumber;
        this.holderName = holderName;
        this.pinHash = pinHash;
        this.balance = openingBalance;
        transactions.add(new Transaction("Opening Deposit", "", openingBalance, balance, true));
    }

    abstract String getType();

    abstract double getMinimumBalance();

    long getAccountNumber() {
        return accountNumber;
    }

    String getHolderName() {
        return holderName;
    }

    String getPinHash() {
        return pinHash;
    }

    void setPinHash(String pinHash) {
        this.pinHash = pinHash;
    }

    double getBalance() {
        return balance;
    }

    List<Transaction> getTransactions() {
        return transactions;
    }

    void credit(double amount, String type, String details) {
        balance = round(balance + amount);
        transactions.add(new Transaction(type, details, amount, balance, true));
    }

    void debit(double amount, String type, String details) throws ATMException {
        if (balance - amount < getMinimumBalance()) {
            throw new ATMException("Insufficient balance. A " + getType() + " account must keep at least Rs. "
                    + String.format("%,.2f", getMinimumBalance()) + ".");
        }
        balance = round(balance - amount);
        transactions.add(new Transaction(type, details, amount, balance, false));
    }

    /** Used for rollback when saving to the file fails. */
    void undoLast(double previousBalance) {
        balance = previousBalance;
        if (!transactions.isEmpty()) {
            transactions.remove(transactions.size() - 1);
        }
    }

    static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}

class SavingsAccount extends Account {
    private static final long serialVersionUID = 2L;

    SavingsAccount(long no, String name, String pinHash, double opening) {
        super(no, name, pinHash, opening);
    }

    @Override
    String getType() {
        return "Savings";
    }

    @Override
    double getMinimumBalance() {
        return 500;
    }
}

class CurrentAccount extends Account {
    private static final long serialVersionUID = 2L;

    CurrentAccount(long no, String name, String pinHash, double opening) {
        super(no, name, pinHash, opening);
    }

    @Override
    String getType() {
        return "Current";
    }

    @Override
    double getMinimumBalance() {
        return 0;
    }
}

/* ======================================================================
 *  BANK: business logic + file handling (serialization)
 * ====================================================================== */
class Bank {
    private final File file;
    private ArrayList<Account> accounts = new ArrayList<>();

    Bank(String fileName) {
        this.file = new File(fileName);
        load();
    }

    @SuppressWarnings("unchecked")
    private void load() {
        if (!file.exists()) {
            return;
        }
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            Object data = in.readObject();
            if (data instanceof ArrayList) {
                accounts = (ArrayList<Account>) data;
            }
        } catch (Exception e) {
            System.err.println("Could not read data file: " + e.getMessage());
            accounts = new ArrayList<>();
        }
    }

    private void save() throws ATMException {
        File temp = new File(file.getPath() + ".tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(temp))) {
            out.writeObject(accounts);
        } catch (IOException e) {
            throw new ATMException("Could not save data: " + e.getMessage());
        }
        try {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ATMException("Could not save data: " + e.getMessage());
        }
    }

    static String hash(long accountNumber, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(("atm:" + accountNumber + ":" + pin).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static final long FIRST_ACCOUNT = 100000000001L;   // 12 digits
    static final long LAST_ACCOUNT = 999999999999L;    // 12 digits

    /** Automatic 12-digit account number in sequence: 100000000001, 100000000002, ... */
    private long nextAccountNumber() throws ATMException {
        long max = FIRST_ACCOUNT - 1;
        for (Account a : accounts) {
            if (a.getAccountNumber() > max) {
                max = a.getAccountNumber();
            }
        }
        if (max >= LAST_ACCOUNT) {
            throw new ATMException("No more account numbers are available.");
        }
        return max + 1;
    }

    /** Shows 100000000001 as "1000 0000 0001". */
    static String formatAccount(long number) {
        String d = String.format("%012d", number);
        return d.substring(0, 4) + " " + d.substring(4, 8) + " " + d.substring(8, 12);
    }

    /** Accepts "100000000001", "1000 0000 0001" or "1000-0000-0001". */
    static long parseAccount(String text) throws ATMException {
        String digits = text == null ? "" : text.replaceAll("[\\s-]", "");
        if (!digits.matches("\\d{12}")) {
            throw new ATMException("Account number must be exactly 12 digits.");
        }
        return Long.parseLong(digits);
    }

    Account findAccount(long number) {
        for (Account a : accounts) {
            if (a.getAccountNumber() == number) {
                return a;
            }
        }
        return null;
    }

    Account register(String name, String type, String pin, String confirm, double opening) throws ATMException {
        name = name == null ? "" : name.trim();
        if (!name.matches("[A-Za-z][A-Za-z .'-]{1,39}")) {
            throw new ATMException("Enter a valid name (letters only, 2 to 40 characters).");
        }
        if (!pin.matches("\\d{4}")) {
            throw new ATMException("PIN must be exactly 4 digits.");
        }
        if (!pin.equals(confirm)) {
            throw new ATMException("PIN and confirm PIN do not match.");
        }
        if (opening <= 0) {
            throw new ATMException("Opening balance must be greater than zero.");
        }
        boolean savings = type.equals("Savings");
        if (savings && opening < 500) {
            throw new ATMException("A Savings account needs at least Rs. 500 to open.");
        }
        long number = nextAccountNumber();
        String pinHash = hash(number, pin);
        Account account = savings ? new SavingsAccount(number, name, pinHash, opening)
                : new CurrentAccount(number, name, pinHash, opening);
        accounts.add(account);
        try {
            save();
        } catch (ATMException e) {
            accounts.remove(account);
            throw e;
        }
        return account;
    }

    Account login(String accountText, String pin) throws ATMException {
        long number;
        try {
            number = parseAccount(accountText);
        } catch (ATMException e) {
            throw new ATMException("Incorrect account number or PIN.");
        }
        Account account = findAccount(number);
        if (account == null || !verifyPin(account, pin)) {
            throw new ATMException("Incorrect account number or PIN.");
        }
        return account;
    }

    boolean verifyPin(Account account, String pin) {
        return pin != null && account.getPinHash().equals(hash(account.getAccountNumber(), pin));
    }

    void deposit(Account account, double amount) throws ATMException {
        checkAmount(amount);
        double old = account.getBalance();
        account.credit(amount, "Deposit", "");
        try {
            save();
        } catch (ATMException e) {
            account.undoLast(old);
            throw e;
        }
    }

    void withdraw(Account account, double amount) throws ATMException {
        checkAmount(amount);
        double old = account.getBalance();
        account.debit(amount, "Withdrawal", "");
        try {
            save();
        } catch (ATMException e) {
            account.undoLast(old);
            throw e;
        }
    }

    void transfer(Account from, long toNumber, double amount) throws ATMException {
        checkAmount(amount);
        Account to = findAccount(toNumber);
        if (to == null) {
            throw new ATMException("Receiver account not found.");
        }
        if (to == from) {
            throw new ATMException("You cannot transfer money to your own account.");
        }
        double oldFrom = from.getBalance();
        double oldTo = to.getBalance();
        from.debit(amount, "Transfer Sent", "to " + formatAccount(to.getAccountNumber()));
        to.credit(amount, "Transfer Received", "from " + formatAccount(from.getAccountNumber()));
        try {
            save();
        } catch (ATMException e) {
            from.undoLast(oldFrom);
            to.undoLast(oldTo);
            throw e;
        }
    }

    void changePin(Account account, String oldPin, String newPin, String confirm) throws ATMException {
        if (!verifyPin(account, oldPin)) {
            throw new ATMException("Current PIN is incorrect.");
        }
        if (!newPin.matches("\\d{4}")) {
            throw new ATMException("New PIN must be exactly 4 digits.");
        }
        if (!newPin.equals(confirm)) {
            throw new ATMException("New PIN and confirm PIN do not match.");
        }
        if (newPin.equals(oldPin)) {
            throw new ATMException("New PIN must be different from the current PIN.");
        }
        String oldHash = account.getPinHash();
        account.setPinHash(hash(account.getAccountNumber(), newPin));
        try {
            save();
        } catch (ATMException e) {
            account.setPinHash(oldHash);
            throw e;
        }
    }

    /** Last 10 transactions, newest last. */
    List<Transaction> miniStatement(Account account) {
        List<Transaction> all = account.getTransactions();
        int from = Math.max(0, all.size() - 10);
        return new ArrayList<>(all.subList(from, all.size()));
    }

    private void checkAmount(double amount) throws ATMException {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
            throw new ATMException("Amount must be greater than zero.");
        }
    }
}

/* ======================================================================
 *  GUI (Swing)
 * ====================================================================== */
class AtmPanel extends JPanel {
    private static final long serialVersionUID = 1L;

    private static final Color NAVY = new Color(16, 34, 77);
    private static final Color BLUE = new Color(47, 107, 255);
    private static final Color BG = new Color(242, 245, 251);
    private static final Color INK = new Color(15, 27, 51);
    private static final Color MUTED = new Color(91, 103, 132);
    private static final Color LINE = new Color(210, 217, 232);
    private static final Font BASE = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font BOLD = new Font("Segoe UI", Font.BOLD, 14);

    private final transient Bank bank;
    private Account current;

    private final CardLayout screens = new CardLayout();
    private final CardLayout pages = new CardLayout();
    private final JPanel pageHolder = new JPanel(pages);

    // login
    private JTextField loginAccount;
    private JPasswordField loginPin;
    // register
    private JTextField regName, regOpening;
    private JComboBox<String> regType;
    private JPasswordField regPin, regConfirm;
    // dashboard
    private final JLabel homeName = new JLabel();
    private final JLabel homeInfo = new JLabel();
    private final JLabel balanceLabel = new JLabel();
    private final JLabel balanceInfo = new JLabel();
    private final JTextArea statementArea = new JTextArea();
    private JTextField depositAmount, withdrawAmount, transferAccount, transferAmount;
    private JPasswordField oldPin, newPin, confirmPin;

    AtmPanel(Bank bank) {
        this.bank = bank;
        setLayout(screens);
        add(buildLogin(), "login");
        add(buildRegister(), "register");
        add(buildDashboard(), "dashboard");
        screens.show(this, "login");
    }

    /* ---------------------------------------------------------------- helpers */

    private static String money(double value) {
        return String.format("Rs. %,.2f", value);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    private void info(String message) {
        JOptionPane.showMessageDialog(this, message, "ATM", JOptionPane.INFORMATION_MESSAGE);
    }

    private static double parseAmount(String text) throws ATMException {
        try {
            double value = Double.parseDouble(text.trim());
            if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0) {
                throw new ATMException("Amount must be greater than zero.");
            }
            return Account.round(value);
        } catch (NumberFormatException e) {
            throw new ATMException("Please enter a valid amount.");
        }
    }

    private JPanel card(final int width) {
        JPanel p = new JPanel() {
            private static final long serialVersionUID = 2L;

            @Override
            public Dimension getPreferredSize() {
                Dimension d = super.getPreferredSize();
                return new Dimension(width, d.height);
            }
        };
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), new EmptyBorder(26, 30, 26, 30)));
        return p;
    }

    private <T extends JComponent> T put(JPanel panel, T component, int gapAfter) {
        component.setAlignmentX(Component.LEFT_ALIGNMENT);
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, component.getPreferredSize().height));
        panel.add(component);
        if (gapAfter > 0) {
            panel.add(Box.createVerticalStrut(gapAfter));
        }
        return component;
    }

    private JLabel heading(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("Segoe UI", Font.BOLD, 24));
        l.setForeground(INK);
        return l;
    }

    private JLabel muted(String text) {
        JLabel l = new JLabel(text);
        l.setFont(BASE);
        l.setForeground(MUTED);
        return l;
    }

    private void styleField(JTextField f) {
        f.setFont(BASE);
        f.setForeground(INK);
        f.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), new EmptyBorder(8, 10, 8, 10)));
    }

    private JTextField textField() {
        JTextField f = new JTextField();
        styleField(f);
        return f;
    }

    private JPasswordField pinField() {
        JPasswordField f = new JPasswordField();
        styleField(f);
        return f;
    }

    private void labeled(JPanel panel, String label, JComponent field) {
        JLabel l = new JLabel(label);
        l.setFont(new Font("Segoe UI", Font.BOLD, 12));
        l.setForeground(MUTED);
        put(panel, l, 4);
        put(panel, field, 12);
    }

    private JButton button(String text, boolean primary) {
        JButton b = new JButton(text);
        b.setFont(BOLD);
        b.setFocusPainted(false);
        b.setContentAreaFilled(false);
        b.setOpaque(true);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(primary ? BLUE : LINE),
                new EmptyBorder(10, 18, 10, 18)));
        b.setBackground(primary ? BLUE : Color.WHITE);
        b.setForeground(primary ? Color.WHITE : INK);
        return b;
    }

    private JPanel centered(JPanel card) {
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setBackground(BG);
        wrap.add(card);
        return wrap;
    }

    private JPanel topLeft(JPanel card) {
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setBackground(BG);
        wrap.setBorder(new EmptyBorder(30, 30, 30, 30));
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.NORTHWEST;
        c.weightx = 1;
        c.weighty = 1;
        wrap.add(card, c);
        return wrap;
    }

    private JPanel buttonRow(JButton... buttons) {
        JPanel row = new JPanel(new GridLayout(1, buttons.length, 10, 0));
        row.setOpaque(false);
        for (JButton b : buttons) {
            row.add(b);
        }
        return row;
    }

    /* ------------------------------------------------------------ login screen */

    private JPanel buildLogin() {
        JPanel c = card(400);
        put(c, heading("ATM Simulation System"), 4);
        put(c, muted("Log in to your account"), 20);
        loginAccount = textField();
        labeled(c, "Account number (12 digits)", loginAccount);
        loginPin = pinField();
        labeled(c, "4-digit PIN", loginPin);
        JButton login = button("Log in", true);
        JButton register = button("Create new account", false);
        put(c, login, 10);
        put(c, register, 0);
        login.addActionListener(e -> doLogin());
        loginPin.addActionListener(e -> doLogin());
        register.addActionListener(e -> screens.show(this, "register"));
        return centered(c);
    }

    private void doLogin() {
        try {
            current = bank.login(loginAccount.getText(), new String(loginPin.getPassword()));
            loginPin.setText("");
            refreshHome();
            pages.show(pageHolder, "home");
            screens.show(this, "dashboard");
        } catch (ATMException ex) {
            loginPin.setText("");
            error(ex.getMessage());
        }
    }

    /* --------------------------------------------------------- register screen */

    private JPanel buildRegister() {
        JPanel c = card(420);
        put(c, heading("Open a new account"), 4);
        put(c, muted("Your account number is created automatically"), 18);
        regName = textField();
        labeled(c, "Full name", regName);
        regType = new JComboBox<>(new String[]{"Savings", "Current"});
        regType.setFont(BASE);
        regType.setBackground(Color.WHITE);
        labeled(c, "Account type", regType);
        regPin = pinField();
        labeled(c, "Create 4-digit PIN", regPin);
        regConfirm = pinField();
        labeled(c, "Confirm PIN", regConfirm);
        regOpening = textField();
        labeled(c, "Opening balance (Savings: minimum Rs. 500)", regOpening);
        JButton create = button("Create account", true);
        JButton back = button("Back to login", false);
        put(c, create, 10);
        put(c, back, 0);
        create.addActionListener(e -> doRegister());
        back.addActionListener(e -> {
            clearRegister();
            screens.show(this, "login");
        });
        return centered(c);
    }

    private void doRegister() {
        try {
            double opening = parseAmount(regOpening.getText());
            Account a = bank.register(regName.getText(), (String) regType.getSelectedItem(),
                    new String(regPin.getPassword()), new String(regConfirm.getPassword()), opening);
            clearRegister();
            loginAccount.setText(Bank.formatAccount(a.getAccountNumber()));
            screens.show(this, "login");
            info("Account created successfully!\n\nYour 12-digit account number is:\n" + Bank.formatAccount(a.getAccountNumber())
                    + "\nPlease remember it. You need it to log in.");
        } catch (ATMException ex) {
            error(ex.getMessage());
        }
    }

    private void clearRegister() {
        regName.setText("");
        regPin.setText("");
        regConfirm.setText("");
        regOpening.setText("");
        regType.setSelectedIndex(0);
    }

    /* -------------------------------------------------------------- dashboard */

    private JPanel buildDashboard() {
        JPanel root = new JPanel(new BorderLayout());
        root.add(buildSidebar(), BorderLayout.WEST);

        pageHolder.setBackground(BG);
        pageHolder.add(buildHomePage(), "home");
        pageHolder.add(buildBalancePage(), "balance");
        pageHolder.add(buildDepositPage(), "deposit");
        pageHolder.add(buildWithdrawPage(), "withdraw");
        pageHolder.add(buildTransferPage(), "transfer");
        pageHolder.add(buildStatementPage(), "statement");
        pageHolder.add(buildPinPage(), "pin");
        root.add(pageHolder, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBackground(NAVY);
        side.setBorder(new EmptyBorder(24, 16, 24, 16));
        side.setPreferredSize(new Dimension(230, 100));

        JLabel brand = new JLabel("ATM System");
        brand.setFont(new Font("Segoe UI", Font.BOLD, 22));
        brand.setForeground(Color.WHITE);
        put(side, brand, 24);

        String[][] items = {{"home", "Home"}, {"balance", "Balance Inquiry"}, {"deposit", "Deposit"},
                {"withdraw", "Withdraw"}, {"transfer", "Fund Transfer"}, {"statement", "Mini Statement"},
                {"pin", "Change PIN"}};
        for (String[] item : items) {
            final String key = item[0];
            JButton b = new JButton(item[1]);
            b.setFont(BOLD);
            b.setForeground(Color.WHITE);
            b.setContentAreaFilled(false);
            b.setBorderPainted(false);
            b.setFocusPainted(false);
            b.setHorizontalAlignment(SwingConstants.LEFT);
            b.setBorder(new EmptyBorder(11, 12, 11, 12));
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.addActionListener(e -> open(key));
            put(side, b, 4);
        }
        side.add(Box.createVerticalGlue());

        JButton logout = button("Logout", false);
        logout.addActionListener(e -> logout());
        put(side, logout, 0);
        return side;
    }

    /** Opens a page. Every operation page asks for the PIN first (PIN verification). */
    private void open(String key) {
        if (current == null) {
            return;
        }
        if (!key.equals("home") && !askPin()) {
            return;
        }
        refresh(key);
        pages.show(pageHolder, key);
    }

    private boolean askPin() {
        for (int attempt = 1; attempt <= 3; attempt++) {
            JPasswordField field = new JPasswordField(12);
            int result = JOptionPane.showConfirmDialog(this,
                    new Object[]{"Enter your 4-digit PIN (attempt " + attempt + " of 3):", field},
                    "PIN Verification", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return false;
            }
            if (bank.verifyPin(current, new String(field.getPassword()))) {
                return true;
            }
            error("Incorrect PIN.");
        }
        error("Too many wrong PIN attempts. You have been logged out.");
        logout();
        return false;
    }

    private void refresh(String key) {
        switch (key) {
            case "home":
                refreshHome();
                break;
            case "balance":
                balanceLabel.setText(money(current.getBalance()));
                balanceInfo.setText("Account " + Bank.formatAccount(current.getAccountNumber()) + "  |  " + current.getType());
                break;
            case "deposit":
                depositAmount.setText("");
                break;
            case "withdraw":
                withdrawAmount.setText("");
                break;
            case "transfer":
                transferAccount.setText("");
                transferAmount.setText("");
                break;
            case "statement":
                showStatement();
                break;
            case "pin":
                oldPin.setText("");
                newPin.setText("");
                confirmPin.setText("");
                break;
            default:
                break;
        }
    }

    private void refreshHome() {
        if (current == null) {
            return;
        }
        homeName.setText("Welcome, " + current.getHolderName());
        homeInfo.setText("Account number " + Bank.formatAccount(current.getAccountNumber()) + "  |  " + current.getType() + " account");
    }

    private void logout() {
        current = null;
        loginAccount.setText("");
        loginPin.setText("");
        screens.show(this, "login");
    }

    /* ------------------------------------------------------------------ pages */

    private JPanel buildHomePage() {
        JPanel c = card(560);
        homeName.setFont(new Font("Segoe UI", Font.BOLD, 26));
        homeName.setForeground(INK);
        homeInfo.setFont(BASE);
        homeInfo.setForeground(MUTED);
        put(c, homeName, 6);
        put(c, homeInfo, 18);
        put(c, muted("Choose an operation from the menu on the left."), 4);
        put(c, muted("Your PIN is asked before every operation."), 0);
        return topLeft(c);
    }

    private JPanel buildBalancePage() {
        JPanel c = card(560);
        put(c, heading("Balance Inquiry"), 14);
        put(c, muted("Available balance"), 4);
        balanceLabel.setFont(new Font("Segoe UI", Font.BOLD, 38));
        balanceLabel.setForeground(BLUE);
        put(c, balanceLabel, 6);
        balanceInfo.setFont(BASE);
        balanceInfo.setForeground(MUTED);
        put(c, balanceInfo, 20);
        JButton back = button("Back to home", false);
        back.addActionListener(e -> open("home"));
        put(c, back, 0);
        return topLeft(c);
    }

    private JPanel buildDepositPage() {
        JPanel c = card(560);
        put(c, heading("Deposit"), 4);
        put(c, muted("Add money to your account"), 18);
        depositAmount = textField();
        labeled(c, "Amount (Rs.)", depositAmount);
        JButton ok = button("Deposit", true);
        JButton cancel = button("Cancel", false);
        put(c, buttonRow(cancel, ok), 0);
        ok.addActionListener(e -> doDeposit());
        depositAmount.addActionListener(e -> doDeposit());
        cancel.addActionListener(e -> open("home"));
        return topLeft(c);
    }

    private void doDeposit() {
        try {
            double amount = parseAmount(depositAmount.getText());
            bank.deposit(current, amount);
            info("Deposit successful.\n\nDeposited: " + money(amount) + "\nNew balance: " + money(current.getBalance()));
            open("home");
        } catch (ATMException ex) {
            error(ex.getMessage());
        }
    }

    private JPanel buildWithdrawPage() {
        JPanel c = card(560);
        put(c, heading("Withdraw"), 4);
        put(c, muted("Take cash from your account"), 18);
        withdrawAmount = textField();
        labeled(c, "Amount (Rs.)", withdrawAmount);
        JButton ok = button("Withdraw", true);
        JButton cancel = button("Cancel", false);
        put(c, buttonRow(cancel, ok), 0);
        ok.addActionListener(e -> doWithdraw());
        withdrawAmount.addActionListener(e -> doWithdraw());
        cancel.addActionListener(e -> open("home"));
        return topLeft(c);
    }

    private void doWithdraw() {
        try {
            double amount = parseAmount(withdrawAmount.getText());
            bank.withdraw(current, amount);
            info("Please collect your cash.\n\nWithdrawn: " + money(amount) + "\nNew balance: " + money(current.getBalance()));
            open("home");
        } catch (ATMException ex) {
            error(ex.getMessage());
        }
    }

    private JPanel buildTransferPage() {
        JPanel c = card(560);
        put(c, heading("Fund Transfer"), 4);
        put(c, muted("Send money to another account"), 18);
        transferAccount = textField();
        labeled(c, "Receiver account number (12 digits)", transferAccount);
        transferAmount = textField();
        labeled(c, "Amount (Rs.)", transferAmount);
        JButton ok = button("Transfer", true);
        JButton cancel = button("Cancel", false);
        put(c, buttonRow(cancel, ok), 0);
        ok.addActionListener(e -> doTransfer());
        transferAmount.addActionListener(e -> doTransfer());
        cancel.addActionListener(e -> open("home"));
        return topLeft(c);
    }

    private void doTransfer() {
        try {
            long receiver = Bank.parseAccount(transferAccount.getText());
            double amount = parseAmount(transferAmount.getText());
            bank.transfer(current, receiver, amount);
            info("Transfer successful.\n\nSent " + money(amount) + " to account " + Bank.formatAccount(receiver)
                    + "\nNew balance: " + money(current.getBalance()));
            open("home");
        } catch (ATMException ex) {
            error(ex.getMessage());
        }
    }

    private JPanel buildStatementPage() {
        JPanel c = card(760);
        put(c, heading("Mini Statement"), 4);
        put(c, muted("Your last 10 transactions"), 14);
        statementArea.setEditable(false);
        statementArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        statementArea.setForeground(INK);
        statementArea.setBorder(new EmptyBorder(8, 8, 8, 8));
        JScrollPane scroll = new JScrollPane(statementArea);
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.setPreferredSize(new Dimension(660, 300));
        put(c, scroll, 14);
        JButton back = button("Back to home", false);
        back.addActionListener(e -> open("home"));
        put(c, back, 0);
        return topLeft(c);
    }

    private void showStatement() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("%-17s %-30s %14s %14s%n", "Date", "Description", "Amount", "Balance"));
        sb.append("-".repeat(78)).append(System.lineSeparator());
        for (Transaction t : bank.miniStatement(current)) {
            sb.append(t).append(System.lineSeparator());
        }
        sb.append("-".repeat(78)).append(System.lineSeparator());
        sb.append("Current balance: ").append(money(current.getBalance()));
        statementArea.setText(sb.toString());
        statementArea.setCaretPosition(0);
    }

    private JPanel buildPinPage() {
        JPanel c = card(560);
        put(c, heading("Change PIN"), 4);
        put(c, muted("Choose a new 4-digit PIN"), 18);
        oldPin = pinField();
        labeled(c, "Current PIN", oldPin);
        newPin = pinField();
        labeled(c, "New PIN", newPin);
        confirmPin = pinField();
        labeled(c, "Confirm new PIN", confirmPin);
        JButton ok = button("Update PIN", true);
        JButton cancel = button("Cancel", false);
        put(c, buttonRow(cancel, ok), 0);
        ok.addActionListener(e -> doChangePin());
        confirmPin.addActionListener(e -> doChangePin());
        cancel.addActionListener(e -> open("home"));
        return topLeft(c);
    }

    private void doChangePin() {
        try {
            bank.changePin(current, new String(oldPin.getPassword()), new String(newPin.getPassword()),
                    new String(confirmPin.getPassword()));
            info("Your PIN was changed successfully.");
            open("home");
        } catch (ATMException ex) {
            error(ex.getMessage());
        }
    }
}

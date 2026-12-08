package Frontend;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

import Backend.CashPayment;
import Backend.IPaymentMethod;
import Backend.Order;
import Backend.OrderItem;
import Backend.Ppn;
import Backend.Product;
import Backend.ProductService;
import Backend.QRISPayment;
import Backend.Tax;
import Backend.TransactionService;

public class CafePOSFrame extends JFrame {
    private ProductService productService = new ProductService();
    private TransactionService transactionService = new TransactionService();
    private List<Product> productList = new ArrayList<>();
    private Order currentOrder;

    private JTextField txtCust = new JTextField("Guest", 10);
    private JTextField txtCashier = new JTextField("Esha", 10);
    private JComboBox<String> cmbProduct = new JComboBox<>();
    private JSpinner spnQty = new JSpinner(new SpinnerNumberModel(1, 1, 50, 1));
    private DefaultTableModel cartModel = new DefaultTableModel(new String[]{"Menu", "Qty", "Price", "Subtotal"}, 0);
    private JLabel lblTotal = new JLabel("Total (+10% VAT): Rp 0");

    private JTextField txtProdId = new JTextField();
    private JTextField txtProdName = new JTextField();
    private JTextField txtProdPrice = new JTextField();
    private JTextField txtProdStock = new JTextField();
    private JTable tblMenu;
    private DefaultTableModel menuModel = new DefaultTableModel(new String[]{"ID", "Name", "Price", "Stock"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private String selectedProductId = null;

    private DefaultTableModel historyModel = new DefaultTableModel(new String[]{"Order ID", "Date", "Customer", "Cashier", "Total"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    public CafePOSFrame() {
        setTitle("Cafe Cashier POS");
        setSize(860, 540);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("1. Cashier (POS)", createPOSPanel());
        tabs.addTab("2. Manage Menu", createMenuPanel());
        tabs.addTab("3. Order History", createHistoryPanel());
        add(tabs);

        newOrder();
        loadData();
    }

    private JPanel createPOSPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton btnAdd = new JButton("+ Add Item");
        btnAdd.addActionListener(e -> addItemToCart());

        top.add(new JLabel("Customer:")); top.add(txtCust);
        top.add(new JLabel("Cashier:"));  top.add(txtCashier);
        top.add(new JLabel("Menu:"));     top.add(cmbProduct);
        top.add(new JLabel("Qty:"));      top.add(spnQty);
        top.add(btnAdd);

        JTable tblCart = new JTable(cartModel);

        JPanel bottom = new JPanel(new BorderLayout());
        lblTotal.setFont(new Font("SansSerif", Font.BOLD, 16));

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnReset = new JButton("Reset Order");
        JButton btnPay = new JButton("Checkout & Pay");
        btnReset.addActionListener(e -> newOrder());
        btnPay.addActionListener(e -> checkoutModal());

        btns.add(btnReset);
        btns.add(btnPay);
        bottom.add(lblTotal, BorderLayout.WEST);
        bottom.add(btns, BorderLayout.EAST);

        p.add(top, BorderLayout.NORTH);
        p.add(new JScrollPane(tblCart), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        return p;
    }

    private void newOrder() {
        String nextId = transactionService.generateNextOrderId();
        currentOrder = new Order(nextId, txtCust.getText().trim(), txtCashier.getText().trim());
        refreshCart();
    }

    private void addItemToCart() {
        int idx = cmbProduct.getSelectedIndex();
        if (idx < 0 || idx >= productList.size()) return;

        Product selected = productList.get(idx);
        int qty = (int) spnQty.getValue();

        int qtyInCart = 0;
        for (OrderItem item : currentOrder.getItems()) {
            if (item.getProduct().getId().equals(selected.getId())) {
                qtyInCart += item.getQuantity();
            }
        }

        if (qty + qtyInCart > selected.getStock()) {
            JOptionPane.showMessageDialog(this, "Insufficient stock! Remaining stock: " + selected.getStock(),
                    "Validation Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        currentOrder.addItem(selected, qty);
        refreshCart();
    }

    private void refreshCart() {
        cartModel.setRowCount(0);
        double sub = 0;
        for (OrderItem item : currentOrder.getItems()) {
            sub += item.getSubtotal();
            cartModel.addRow(new Object[]{
                item.getProduct().getName(), item.getQuantity(), item.getUnitPrice(), item.getSubtotal()
            });
        }
        double totalWithTax = sub + new Ppn().calculateTax(sub);
        lblTotal.setText("Total (+10% VAT): Rp " + (int) totalWithTax);
    }

    private void checkoutModal() {
        if (currentOrder.getItems().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Your cart is still empty!",
                    "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (txtCust.getText().trim().isEmpty() || txtCashier.getText().trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Customer and Cashier fields cannot be empty!",
                    "Validation Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        String freshOrderId = transactionService.generateNextOrderId();
        Order finalOrder = new Order(freshOrderId, txtCust.getText().trim(), txtCashier.getText().trim());
        for (OrderItem item : currentOrder.getItems()) {
            finalOrder.addItem(item.getProduct(), item.getQuantity());
        }

        Tax ppn = new Ppn();
        double subtotal = 0;
        for (OrderItem item : finalOrder.getItems()) {
            subtotal += item.getSubtotal();
        }
        double grandTotal = subtotal + ppn.calculateTax(subtotal);

        String[] options = {"Cash", "QRIS"};
        int choice = JOptionPane.showOptionDialog(this,
                "Total Bill: Rp " + (int) grandTotal + "\nSelect payment method:",
                "Checkout Payment", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, options, options[0]);

        if (choice == -1) return;

        IPaymentMethod payment;
        try {
            if (choice == 0) {
                String input = JOptionPane.showInputDialog(this, "Enter cash amount (Rp):");
                if (input == null) return;
                payment = new CashPayment(Double.parseDouble(input.trim()));
            } else {
                String wallet = JOptionPane.showInputDialog(this, "E-Wallet Provider (GoPay/Dana/OVO):");
                if (wallet == null || wallet.trim().isEmpty()) return;
                payment = new QRISPayment(wallet.trim());
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Payment amount must be a valid number!",
                    "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (transactionService.checkout(finalOrder, payment, ppn)) {
            String paymentInfo = (payment instanceof CashPayment)
                    ? "Cash | Change: Rp " + (int) ((CashPayment) payment).getChange(grandTotal)
                    : "QRIS (" + ((QRISPayment) payment).geteWallet() + ")";

            JOptionPane.showMessageDialog(this,
                    "TRANSACTION SUCCESSFUL!\nOrder ID: " + finalOrder.getOrderId()
                    + "\nCustomer: " + finalOrder.getCustomerName()
                    + "\nTotal: Rp " + (int) grandTotal
                    + "\nMethod: " + paymentInfo,
                    "Payment Receipt", JOptionPane.INFORMATION_MESSAGE);

            newOrder();
            loadData();
        } else {
            JOptionPane.showMessageDialog(this, "Payment failed! Insufficient cash or database error.",
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JPanel createMenuPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(12, 12, 12, 12));

        JPanel form = new JPanel(new GridLayout(4, 2, 10, 8));
        form.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));
        form.add(new JLabel("Product ID (e.g. P05)"));
        form.add(txtProdId);
        form.add(new JLabel("Menu Name"));
        form.add(txtProdName);
        form.add(new JLabel("Price (Rp)"));
        form.add(txtProdPrice);
        form.add(new JLabel("Stock"));
        form.add(txtProdStock);

        tblMenu = new JTable(menuModel);
        tblMenu.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && tblMenu.getSelectedRow() != -1) {
                fillMenuForm();
            }
        });

        JButton btnSave = new JButton("Save");
        JButton btnUpdate = new JButton("Update");
        JButton btnDelete = new JButton("Delete");
        JButton btnReset = new JButton("Reset");

        btnSave.addActionListener(e -> saveMenu());
        btnUpdate.addActionListener(e -> updateMenu());
        btnDelete.addActionListener(e -> deleteMenu());
        btnReset.addActionListener(e -> resetMenuForm());

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER));
        bottom.add(btnSave);
        bottom.add(btnUpdate);
        bottom.add(btnDelete);
        bottom.add(btnReset);

        p.add(form, BorderLayout.NORTH);
        p.add(new JScrollPane(tblMenu), BorderLayout.CENTER);
        p.add(bottom, BorderLayout.SOUTH);
        return p;
    }

    private boolean validateMenuInput() {
        String id = txtProdId.getText().trim();
        String name = txtProdName.getText().trim();
        String priceStr = txtProdPrice.getText().trim();
        String stockStr = txtProdStock.getText().trim();

        if (id.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Product ID must not be blank!", "Validation Error", JOptionPane.ERROR_MESSAGE);
            txtProdId.requestFocus();
            return false;
        }
        if (name.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Menu name must not be blank!", "Validation Error", JOptionPane.ERROR_MESSAGE);
            txtProdName.requestFocus();
            return false;
        }
        try {
            double price = Double.parseDouble(priceStr);
            if (price < 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Price must be a valid positive number!", "Validation Error", JOptionPane.ERROR_MESSAGE);
            txtProdPrice.requestFocus();
            return false;
        }
        try {
            int stock = Integer.parseInt(stockStr);
            if (stock < 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Stock must be a valid integer!", "Validation Error", JOptionPane.ERROR_MESSAGE);
            txtProdStock.requestFocus();
            return false;
        }
        return true;
    }

    private void saveMenu() {
        if (!validateMenuInput()) return;

        Product pr = new Product(
            txtProdId.getText().trim(),
            txtProdName.getText().trim(),
            Double.parseDouble(txtProdPrice.getText().trim()),
            Integer.parseInt(txtProdStock.getText().trim())
        );

        if (productService.addProduct(pr)) {
            JOptionPane.showMessageDialog(this, "Successfully saved");
            resetMenuForm();
            loadData();
        } else {
            JOptionPane.showMessageDialog(this, "Failed to save! Product ID might already exist.",
                    "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void updateMenu() {
        if (selectedProductId == null) {
            JOptionPane.showMessageDialog(this, "Select data first");
            return;
        }
        if (!validateMenuInput()) return;

        Product updated = new Product(
            selectedProductId,
            txtProdName.getText().trim(),
            Double.parseDouble(txtProdPrice.getText().trim()),
            Integer.parseInt(txtProdStock.getText().trim())
        );

        if (productService.updateProduct(updated)) {
            JOptionPane.showMessageDialog(this, "Successfully updated");
            resetMenuForm();
            loadData();
        } else {
            JOptionPane.showMessageDialog(this, "Failed to update menu!",
                    "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void deleteMenu() {
        if (selectedProductId == null) {
            JOptionPane.showMessageDialog(this, "Select data first");
            return;
        }

        if (productService.deleteProduct(selectedProductId)) {
            JOptionPane.showMessageDialog(this, "Successfully deleted");
            resetMenuForm();
            loadData();
        } else {
            JOptionPane.showMessageDialog(this, "Failed to delete! Product may still be referenced in order history.",
                    "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void fillMenuForm() {
        int row = tblMenu.getSelectedRow();
        if (row < 0 || row >= menuModel.getRowCount()) return;

        selectedProductId = menuModel.getValueAt(row, 0).toString();
        txtProdId.setText(selectedProductId);
        txtProdId.setEditable(false);
        txtProdName.setText(menuModel.getValueAt(row, 1).toString());
        txtProdPrice.setText(menuModel.getValueAt(row, 2).toString());
        txtProdStock.setText(menuModel.getValueAt(row, 3).toString());
    }

    private void resetMenuForm() {
        txtProdId.setText("");
        txtProdId.setEditable(true);
        txtProdName.setText("");
        txtProdPrice.setText("");
        txtProdStock.setText("");
        selectedProductId = null;
        if (tblMenu != null) {
            tblMenu.clearSelection();
        }
    }

    private JPanel createHistoryPanel() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(12, 12, 12, 12));
        p.add(new JScrollPane(new JTable(historyModel)), BorderLayout.CENTER);
        return p;
    }

    private void loadData() {
        if (tblMenu != null) {
            tblMenu.clearSelection();
        }
        cmbProduct.removeAllItems();
        menuModel.setRowCount(0);
        productList = productService.getAll();

        for (Product pr : productList) {
            cmbProduct.addItem(pr.getName() + " - Rp" + (int) pr.getPrice() + " (Stock: " + pr.getStock() + ")");
            menuModel.addRow(new Object[]{pr.getId(), pr.getName(), pr.getPrice(), pr.getStock()});
        }

        historyModel.setRowCount(0);
        for (Order o : transactionService.getHistory()) {
            double sub = 0;
            for (OrderItem item : o.getItems()) {
                sub += item.getSubtotal();
            }
            double total = sub + new Ppn().calculateTax(sub);
            historyModel.addRow(new Object[]{
                o.getOrderId(), o.getOrderDate(), o.getCustomerName(), o.getCashierName(), "Rp " + (int) total
            });
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new CafePOSFrame().setVisible(true));
    }
}
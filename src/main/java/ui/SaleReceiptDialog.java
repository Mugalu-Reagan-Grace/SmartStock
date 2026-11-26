package ui;

import java.awt.BorderLayout;
import java.awt.Frame;
import java.awt.Font;
import java.awt.print.PrinterException;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import model.SaleReceipt;
import model.SaleReceiptItem;
import service.InventoryService;

/** Printable, human-readable receipt preview for a completed cashier sale. */
public class SaleReceiptDialog extends JDialog {
    public SaleReceiptDialog(Frame owner, SaleReceipt receipt) {
        super(owner, "Receipt " + receipt.receiptNumber(), true);
        JTextArea preview = new JTextArea(format(receipt), 24, 48);
        preview.setEditable(false);
        preview.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        preview.setCaretPosition(0);
        JButton print = new JButton("Print receipt");
        JButton close = new JButton("Close");
        print.addActionListener(event -> {
            try {
                preview.print();
            } catch (PrinterException e) {
                JOptionPane.showMessageDialog(this, "Could not print the receipt: " + e.getMessage(),
                        "Print receipt", JOptionPane.ERROR_MESSAGE);
            }
        });
        close.addActionListener(event -> dispose());
        JPanel actions = new JPanel();
        actions.add(print);
        actions.add(close);
        setLayout(new BorderLayout(8, 8));
        add(new JScrollPane(preview), BorderLayout.CENTER);
        add(actions, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
    }

    private static String format(SaleReceipt receipt) {
        StringBuilder text = new StringBuilder();
        text.append("SMARTSTOCK - SALES RECEIPT\n")
                .append("Receipt: ").append(receipt.receiptNumber()).append('\n')
                .append("Date: ").append(receipt.timestamp().toString().replace('T', ' ')).append('\n')
                .append("Branch: ").append(receipt.location()).append('\n')
                .append("Payment: ").append(receipt.paymentMethod().displayName()).append("\n\n")
                .append("Item                 Qty   Unit price      Total\n")
                .append("-------------------------------------------------\n");
        for (SaleReceiptItem item : receipt.items()) {
            text.append(item.name()).append(" [").append(item.barcode()).append("]\n")
                    .append(String.format(java.util.Locale.US, "  %-17s %3d   %10s   %10s%n",
                            item.unitOfMeasure(), item.quantity(),
                            InventoryService.displayMoney(item.unitPrice()),
                            InventoryService.displayMoney(item.lineTotal())));
        }
        text.append("-------------------------------------------------\n")
                .append(String.format(java.util.Locale.US, "Subtotal: UGX %s%n",
                        InventoryService.displayMoney(receipt.subtotal())))
                .append(String.format(java.util.Locale.US, "Total:    UGX %s%n",
                        InventoryService.displayMoney(receipt.total())))
                .append(String.format(java.util.Locale.US, "Paid:     UGX %s%n",
                        InventoryService.displayMoney(receipt.amountTendered())))
                .append(String.format(java.util.Locale.US, "Change:   UGX %s%n",
                        InventoryService.displayMoney(receipt.changeDue())))
                .append("\n");
        return text.append("\nThank you for your purchase.\n").toString();
    }
}

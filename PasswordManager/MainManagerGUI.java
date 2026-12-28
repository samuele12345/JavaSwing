import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPasswordField;

public class MainManagerGUI {
    private final JFrame frame;
    private PasswordManagerGUI passwordManagerGUI;
    private OttieniDatiGUI ottieniDatiGUI;

    public MainManagerGUI() {
        frame = new JFrame("Password Manager");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(400, 220);
        frame.setResizable(false);
        frame.setLocationRelativeTo(null);
        frame.setLayout(null);

        JButton butAggiungi = new JButton("Sezione Aggiunta");
        butAggiungi.setBounds(40, 10, 150, 25);
        JButton buttonOttieni = new JButton("Ottieni Dati");
        buttonOttieni.setBounds(200, 10, 150, 25);

        JLabel passLabel = new JLabel("Passphrase master:");
        passLabel.setBounds(40, 45, 130, 25);
        JPasswordField passField = new JPasswordField();
        passField.setBounds(175, 45, 175, 25);

        JLabel hint = new JLabel("Primo avvio: scegli una passphrase di almeno 12 caratteri.");
        hint.setBounds(40, 78, 330, 25);
        JLabel message = new JLabel("");
        message.setBounds(40, 115, 330, 25);

        frame.add(butAggiungi);
        frame.add(buttonOttieni);
        frame.add(passLabel);
        frame.add(passField);
        frame.add(hint);
        frame.add(message);
        frame.setVisible(true);

        butAggiungi.addActionListener(e -> {
            PasswordService vault = unlockVault(passField, message);
            if (vault != null) {
                frame.dispose();
                passwordManagerGUI = new PasswordManagerGUI(vault);
            }
        });

        buttonOttieni.addActionListener(e -> {
            PasswordService vault = unlockVault(passField, message);
            if (vault != null) {
                frame.dispose();
                ottieniDatiGUI = new OttieniDatiGUI(vault);
            }
        });
    }

    private PasswordService unlockVault(JPasswordField passwordField, JLabel message) {
        char[] masterPassword = passwordField.getPassword();
        passwordField.setText("");
        try {
            if (masterPassword.length < 12) {
                message.setText("La passphrase deve contenere almeno 12 caratteri.");
                return null;
            }
            return new PasswordService(masterPassword);
        } catch (GeneralSecurityException e) {
            message.setText("Passphrase errata o archivio non valido.");
            return null;
        } catch (IOException e) {
            message.setText("Impossibile leggere o salvare l'archivio.");
            return null;
        } catch (IllegalArgumentException e) {
            message.setText(e.getMessage());
            return null;
        } finally {
            Arrays.fill(masterPassword, '\0');
        }
    }
}

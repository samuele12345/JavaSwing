
import javax.swing.SwingUtilities;

/** Punto di ingresso dell'applicazione Password Manager. */
public class Main {
    // Riferimento mantenuto per evitare che l'istanza GUI venga considerata inutilizzata.
    @SuppressWarnings("unused")
    private static MainManagerGUI app;

    public static void main(String[] args){
        // Avvia la GUI nel thread grafico di Swing (EDT), come richiesto da Swing.
        SwingUtilities.invokeLater(() -> {
            app = new MainManagerGUI();
        });
    }
}

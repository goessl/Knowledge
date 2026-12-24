package genealogy.matricula;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Window;
import java.io.IOException;
import java.util.Objects;
import javax.imageio.ImageIO;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;



public class MatriculaViewer extends JPanel {
    
    public MatriculaViewer(final Matricula value) throws NullPointerException {
        Objects.requireNonNull(value);
        initComponents();
        tfUrl.setText(value.getUrl());
        tfFilename.setText(value.getFilename());
        try {
            pCenter.setBufferedImage(ImageIO.read(value.getStream()));
        } catch(final IOException ex) {
            pCenter.setBufferedImage(null);
        }
    }
    
    public static void showViewDialog(final Component parent, final Matricula matricula) {
        final JDialog dialog = new JDialog(windowOf(parent));
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.add(new MatriculaViewer(matricula), BorderLayout.CENTER);
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
    
    private static Window windowOf(final Component c) {
        if(c == null) {
            return null;
        }
        if(c instanceof Window) {
            return (Window)c;
        } else {
            return SwingUtilities.getWindowAncestor(c);
        }
    }
    
    
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        pNorth = new javax.swing.JPanel();
        tfUrl = new javax.swing.JTextField();
        tfFilename = new javax.swing.JTextField();
        pCenter = new betterswing.images.AdvancedImagePanel();

        setLayout(new java.awt.BorderLayout());

        pNorth.setLayout(new java.awt.GridLayout(0, 1));

        tfUrl.setEditable(false);
        pNorth.add(tfUrl);

        tfFilename.setEditable(false);
        pNorth.add(tfFilename);

        add(pNorth, java.awt.BorderLayout.NORTH);
        add(pCenter, java.awt.BorderLayout.CENTER);
    }// </editor-fold>//GEN-END:initComponents
            
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private betterswing.images.AdvancedImagePanel pCenter;
    private javax.swing.JPanel pNorth;
    private javax.swing.JTextField tfFilename;
    private javax.swing.JTextField tfUrl;
    // End of variables declaration//GEN-END:variables
}

package genealogy.matricula;

import betterswing.editor.EditorComponent;
import betterswing.images.BufferedImagePanel;
import betterswing.indicators.IndicatorPosition;
import betterswing.indicators.StateIndicator;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Objects;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;



public class MatriculaPanel extends BufferedImagePanel
        implements EditorComponent<Matricula> {
    
    public static final Matricula DEFAULT_VALUE = null;
    
    private Matricula initial, value;
    private boolean editable = true;
    private final StateIndicator<NullOrBroken> indicator = new StateIndicator<>(this, IndicatorPosition.CENTER);
    
    
    private final Action viewAction = new AbstractAction("View") {
        @Override
        public void actionPerformed(final ActionEvent evt) {
            MatriculaViewer.showViewDialog(MatriculaPanel.this, value);
        }
    };
    private final Action setAction = new AbstractAction("Set ...") {
        @Override
        public void actionPerformed(final ActionEvent evt) {
            final String url = JOptionPane.showInputDialog(
                    MatriculaPanel.this, "URL:",
                    "Set matricula", JOptionPane.QUESTION_MESSAGE);
            if(url != null) {
                try {
                    updateValue(MatriculaDownloader.download(url));
                } catch(final IOException ex) {
                    JOptionPane.showMessageDialog(
                            MatriculaPanel.this, ex.getMessage(),
                            "IOException", JOptionPane.ERROR_MESSAGE);
                }
            }
        }
    };
    private final Action removeAction = new AbstractAction("Remove") {
        @Override
        public void actionPerformed(final ActionEvent evt) {
            updateValue(null);
        }
    };
    
    private Action getSingleAction() {
        if(viewAction.isEnabled() && !setAction.isEnabled() && !removeAction.isEnabled()) {
            return viewAction;
        } else if(!viewAction.isEnabled() && setAction.isEnabled() && !removeAction.isEnabled()) {
            return setAction;
        } else if(!viewAction.isEnabled() && !setAction.isEnabled() && removeAction.isEnabled()) {
            return removeAction;
        }
        return null;
    }
    
    
    public MatriculaPanel() {
        this(DEFAULT_VALUE);
    }
    
    public MatriculaPanel(final Matricula value) {
        setPreferredSize(new Dimension(160, 120));
        
        final JPopupMenu menu = new JPopupMenu();
        menu.add(viewAction);
        menu.add(setAction);
        menu.add(removeAction);
        setComponentPopupMenu(menu);
        
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(final MouseEvent e) {
                if(e.getClickCount()==2 && SwingUtilities.isLeftMouseButton(e)) {
                    final Action singleAction = getSingleAction();
                    if(singleAction != null) {
                        singleAction.actionPerformed(null);
                    } else {
                        menu.show(e.getComponent(), e.getX(), e.getY());
                    }
                }
            }
        });
        
        set(value);
    }
    
    
    
    @Override
    public void setEditable(final boolean editable) {
        this.editable = editable;
        updateActions();
    }
    
    @Override
    public boolean isDirty() {
        return !Objects.equals(get(), initial);
    }
    
    @Override
    public Matricula get() {
        return value;
    }
    
    @Override
    public void set(final Matricula value) {
        initial = value;
        updateValue(value);
    }
    
    private void updateValue(final Matricula value) {
        this.value = value;
        if(value != null) {
            try {
                final BufferedImage image = ImageIO.read(value.getStream());
                setBufferedImage(image);
                indicator.setState(image!=null ? null : NullOrBroken.BROKEN);
            } catch(final IOException ex) {
                setBufferedImage(null);
                indicator.setState(NullOrBroken.BROKEN);
            }
        } else {
            setBufferedImage(null);
            indicator.setState(NullOrBroken.NULL);
        }
        updateActions();
    }
    
    private void updateActions() {
        viewAction.setEnabled(value != null);
        setAction.setEnabled(editable);
        removeAction.setEnabled(editable && value!=null);
    }
    
    
    public static enum NullOrBroken {
        NULL("<null>"), BROKEN("<broken>");
        
        private final String indicator;
        
        private NullOrBroken(final String indicator) {
            this.indicator = indicator;
        }
        
        @Override
        public String toString() {
            return indicator;
        }
    }
}

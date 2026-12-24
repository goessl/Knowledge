package knowledge.ink;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Consumer;
import javax.swing.Icon;



/**
 * The icons of the ink editor's tools, drawn instead of loaded: sharp at any
 * scale of the screen. Ink is red as in the image, selections are dashed.
 * Pale on a disabled button.
 */
enum ToolIcon implements Icon {

    UNDO(ToolIcon::undo),
    REDO(ToolIcon::redo),
    HAND(ToolIcon::hand),
    RECTANGLE(ToolIcon::rectangle),
    LASSO(ToolIcon::lasso),
    PEN(ToolIcon::pen),
    ERASER(ToolIcon::eraser),
    FILL(ToolIcon::fill),
    WAND(ToolIcon::wand),
    ERASE_AREA(ToolIcon::eraseArea),
    VERIFY(ToolIcon::verify);

    private static final int SIZE = 32;
    private static final Color DARK = new Color(0x3A4250);
    private static final Color INK = new Color(0xD42A1E);
    private static final Color YELLOW = new Color(0xF4B73B);
    private static final Color BLUE = new Color(0x2F74D0);
    private static final Color PINK = new Color(0xF29BA9);

    private final Consumer<Graphics2D> drawing;

    ToolIcon(final Consumer<Graphics2D> drawing) {
        this.drawing = drawing;
    }



    @Override
    public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
        final Graphics2D g2 = (Graphics2D)g.create();
        g2.translate(x, y);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if(c != null && !c.isEnabled()) {
            g2.setComposite(AlphaComposite.SrcOver.derive(0.3f));
        }
        drawing.accept(g2);
        g2.dispose();
    }

    @Override
    public int getIconWidth() {
        return SIZE;
    }

    @Override
    public int getIconHeight() {
        return SIZE;
    }



    private static BasicStroke round(final double width) {
        return new BasicStroke((float)width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    /** Fills with the color, outlined dark. */
    private static void solid(final Graphics2D g, final Shape shape, final Color color) {
        g.setColor(color);
        g.fill(shape);
        g.setColor(DARK);
        g.setStroke(round(1.6));
        g.draw(shape);
    }

    /** Like a selection's outline. */
    private static void dashed(final Graphics2D g, final Shape shape) {
        g.setColor(DARK);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10, new float[] {4, 2.6f}, 0));
        g.draw(shape);
    }

    /** A freehand outline with its loose end. */
    private static Shape loop() {
        final Path2D.Double path = new Path2D.Double();
        path.moveTo(8, 29);
        path.curveTo(12, 28, 12, 25, 9, 23);
        path.curveTo(1, 18, 3, 7, 13, 5);
        path.curveTo(23, 3, 31, 9, 29, 16);
        path.curveTo(27, 24, 15, 27, 9, 23);
        return path;
    }

    private static void handwriting(final Graphics2D g) {
        final Path2D.Double path = new Path2D.Double();
        path.moveTo(9, 18);
        path.curveTo(11, 10, 15, 10, 13.5, 16);
        path.curveTo(12.5, 21, 16.5, 19, 17.5, 15);
        path.curveTo(18.5, 11, 21, 13, 19.5, 17);
        path.curveTo(19, 20, 22, 19, 23.5, 15.5);
        g.setColor(INK);
        g.setStroke(round(2.2));
        g.draw(path);
    }

    private static void undo(final Graphics2D g) {
        g.setColor(BLUE);
        g.setStroke(round(2.8));
        final Path2D.Double path = new Path2D.Double();
        path.moveTo(7, 12);
        path.lineTo(19, 12);
        path.curveTo(28, 12, 28, 25, 19, 25);
        path.lineTo(12, 25);
        path.moveTo(12.5, 6);
        path.lineTo(6.5, 12);
        path.lineTo(12.5, 18);
        g.draw(path);
    }

    private static void redo(final Graphics2D g) {
        g.translate(SIZE, 0);
        g.scale(-1, 1);
        undo(g);
    }

    private static void rectangle(final Graphics2D g) {
        dashed(g, new Rectangle2D.Double(4, 7, 24, 18));
        handwriting(g);
    }

    private static void lasso(final Graphics2D g) {
        dashed(g, loop());
        handwriting(g);
    }

    private static void eraseArea(final Graphics2D g) {
        dashed(g, loop());
        g.setColor(INK);
        g.setStroke(round(3));
        g.draw(new Line2D.Double(12, 11, 20, 19));
        g.draw(new Line2D.Double(20, 11, 12, 19));
    }

    private static void hand(final Graphics2D g) {
        final Area hand = new Area(new RoundRectangle2D.Double(9.5, 14, 16, 14, 9, 9));
        final double[][] fingers = {{11.5, 9, 18}, {15.5, 6, 18}, {19.5, 7, 18}, {23.5, 10.5, 20}};
        for(final double[] finger : fingers) {
            hand.add(new Area(round(4).createStrokedShape(new Line2D.Double(finger[0], finger[1], finger[0], finger[2]))));
        }
        hand.add(new Area(round(4).createStrokedShape(new Line2D.Double(6.5, 17.5, 11.5, 24))));
        solid(g, hand, Color.WHITE);
        g.setStroke(round(1.2)); //between the fingers
        for(final double x : new double[] {13.5, 17.5, 21.5}) {
            g.draw(new Line2D.Double(x, 11, x, 16));
        }
    }

    private static void pen(final Graphics2D g) {
        g.setColor(INK);
        g.setStroke(round(2.4));
        final Path2D.Double line = new Path2D.Double();
        line.moveTo(7, 26.5);
        line.curveTo(13, 30, 17, 24, 27, 27);
        g.draw(line);

        g.rotate(Math.toRadians(45), 7, 25);
        final Path2D.Double tip = new Path2D.Double();
        tip.moveTo(7, 25);
        tip.lineTo(3.5, 18);
        tip.lineTo(10.5, 18);
        tip.closePath();
        solid(g, tip, new Color(0xF7E3C4));
        solid(g, new Rectangle2D.Double(3.5, 2, 7, 16), YELLOW);
        solid(g, new Rectangle2D.Double(3.5, -1.5, 7, 3.5), PINK);
        g.setColor(DARK);
        g.fill(new Ellipse2D.Double(5.9, 22.2, 2.2, 3));
    }

    private static void eraser(final Graphics2D g) {
        g.setColor(DARK);
        g.setStroke(round(1.6));
        g.draw(new Line2D.Double(14, 27.5, 28, 27.5));
        g.rotate(Math.toRadians(-40), 16, 16);
        solid(g, new RoundRectangle2D.Double(3, 10.5, 25, 12, 4, 4), PINK);
        solid(g, new Rectangle2D.Double(13, 10.5, 11, 12), Color.WHITE);
        g.setColor(PINK);
        g.fill(new Rectangle2D.Double(24, 11.3, 2.5, 10.4));
    }

    private static void fill(final Graphics2D g) {
        final Path2D.Double drop = new Path2D.Double();
        drop.moveTo(27, 18);
        drop.curveTo(30.5, 23, 30, 27, 27, 27);
        drop.curveTo(24, 27, 23.5, 23, 27, 18);
        g.setColor(INK);
        g.fill(drop);

        final Path2D.Double bucket = new Path2D.Double();
        bucket.moveTo(14, 6);
        bucket.lineTo(25.5, 17.5);
        bucket.lineTo(14.5, 27);
        bucket.lineTo(4, 16);
        bucket.closePath();
        solid(g, bucket, Color.WHITE);
        final Area ink = new Area(bucket);
        ink.intersect(new Area(new Rectangle2D.Double(0, 16.5, SIZE, SIZE)));
        solid(g, ink, INK);
        g.draw(new Line2D.Double(9, 3.5, 17, 12)); //handle
    }

    private static void wand(final Graphics2D g) {
        g.setStroke(round(4.4));
        g.setColor(DARK);
        g.draw(new Line2D.Double(6, 26, 18, 14));
        g.setStroke(round(2));
        g.setColor(Color.WHITE);
        g.draw(new Line2D.Double(16, 16, 18, 14));
        star(g, 23.5, 8.5, 6);
        star(g, 12, 7, 3.5);
        star(g, 26, 20.5, 3.5);
    }

    private static void star(final Graphics2D g, final double x, final double y, final double r) {
        final Path2D.Double star = new Path2D.Double();
        for(int i=0; i<8; i++) {
            final double d = i % 2 == 0 ? r : r * 0.36;
            final double px = x + d * Math.sin(Math.PI * i / 4);
            final double py = y - d * Math.cos(Math.PI * i / 4);
            if(i == 0) {
                star.moveTo(px, py);
            } else {
                star.lineTo(px, py);
            }
        }
        star.closePath();
        g.setColor(YELLOW);
        g.fill(star);
        g.setColor(new Color(0xB97A10));
        g.setStroke(round(0.9));
        g.draw(star);
    }

    private static void verify(final Graphics2D g) {
        g.setColor(DARK);
        g.setStroke(round(4.2));
        g.draw(new Line2D.Double(21.5, 21.5, 27.5, 27.5));
        solid(g, new Ellipse2D.Double(4, 4, 19, 19), Color.WHITE);
        g.setColor(INK);
        g.fill(new Ellipse2D.Double(8, 10, 6, 6));
        g.fill(new Ellipse2D.Double(15.5, 8.5, 3, 3));
        g.fill(new Ellipse2D.Double(15, 15.5, 2, 2));
    }
}

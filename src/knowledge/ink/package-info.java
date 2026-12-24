/**
 * The ink stating a value, marked on the image of its evidence: {@link knowledge.ink.Ink}
 * holds it, the {@link knowledge.ink.InkEditor} marks it, an
 * {@link knowledge.ink.InkLayer} shows it over the image in a
 * {@link knowledge.ink.LayeredImagePanel}.
 * <p>
 * Binarizing and the editor's tools come from Paleography: the ink of a
 * rectangle or a lasso's inside is detected by a cutoff, two cutoffs or
 * adaptively ({@link knowledge.ink.Thresholder}), of a channel or the
 * distance to picked ink colors; the result is corrected with pen, eraser,
 * fill, wand and by erasing areas, every change undoable
 * ({@link knowledge.ink.BitmapRecorder}).
 */
package knowledge.ink;

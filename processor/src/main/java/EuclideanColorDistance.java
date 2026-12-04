/**
 * A ColorDistanceFinder that measures how far apart two colors are as the straight-line
 * (Euclidean) distance between them in RGB space.
 */
public class EuclideanColorDistance implements ColorDistanceFinder {
    /**
     * Returns the euclidean color distance between two hex RGB colors.
     * 
     * Each color is represented as a 24-bit integer in the form 0xRRGGBB, where
     * RR is the red component, GG is the green component, and BB is the blue component,
     * each ranging from 0 to 255.
     * 
     * The Euclidean color distance is calculated by treating each color as a point
     * in 3D space (red, green, blue) and applying the Euclidean distance formula:
     * 
     * sqrt((r1 - r2)^2 + (g1 - g2)^2 + (b1 - b2)^2)
     * 
     * This gives a measure of how visually different the two colors are.
     * 
     * @param colorA the first color as a 24-bit hex RGB integer
     * @param colorB the second color as a 24-bit hex RGB integer
     * @return the Euclidean distance between the two colors
     */
    @Override
    public double distance(int colorA, int colorB) {

        // Pull each channel straight out of the packed int. This runs once per pixel, so it
        // avoids creating Color objects and arrays. The alpha byte is ignored by the masks.
        double deltaR = ((colorB >> 16) & 0xFF) - ((colorA >> 16) & 0xFF);
        double deltaG = ((colorB >> 8) & 0xFF) - ((colorA >> 8) & 0xFF);
        double deltaB = (colorB & 0xFF) - (colorA & 0xFF);

        //Distance formula: sqrt((r1 - r2)^2 + (g1 - g2)^2 + (b1 - b2)^2)
        double euclideanColorDistance = Math.sqrt((deltaR * deltaR) + (deltaG * deltaG) + (deltaB * deltaB));
        
        return euclideanColorDistance;
    }
}

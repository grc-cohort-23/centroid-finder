public class BasketballDistance {

    private Coordinate previous;
    private double totalDistance = 0;

    public double addCoordinate(Coordinate current) {
        if (current == null) {
            previous = null;
            return 0;
        }

        double distance = 0;

        if (previous != null) {
            double dx = (double) current.x() - previous.x();
            double dy = (double) current.y() - previous.y();

            distance = Math.sqrt(dx * dx + dy * dy);
            totalDistance += distance;
        }

        previous = current;

        return distance;
    }

    public double getTotalDistance() {
        return totalDistance;
    }
}

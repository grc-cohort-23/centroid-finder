/**
 * A Kalman filter that tracks a bounding box through video frames.
 *
 * <p>State vector: {@code [cx, cy, w, h, vx, vy, vw, vh]} where {@code cx, cy} is the box center,
 * {@code w, h} is its size, and the {@code v*} components are the corresponding velocities.
 * The model is constant-velocity: each prediction adds the velocity to the position. The box
 * size is treated as slow-moving, so its velocity prior is small but not zero.
 *
 * <p>The filter is a straight implementation of the standard discrete-time Kalman equations:
 * <pre>
 *   predict:  x̂ = F·x,       P = F·P·Fᵀ + Q
 *   update:   y = z − H·x̂,   S = H·P·Hᵀ + R,   K = P·Hᵀ·S⁻¹
 *             x = x̂ + K·y,   P = (I − K·H)·P
 * </pre>
 * No external linear-algebra library is used; all matrices are fixed 8×8 or 4×4.
 */
public class KalmanBox {

    private static final int STATE_DIM = 8;
    private static final int MEAS_DIM = 4;

    // F: constant-velocity transition (identity + dt=1 in upper-right 4×4 block)
    private static final double[][] F = buildF();
    // H: measurement selects the first 4 state components
    private static final double[][] H = buildH();
    // Q: process noise — small for position, slightly larger for velocity
    private static final double[][] Q = buildQ();
    // R: measurement noise
    private static final double[][] R = buildR();

    private final double[] x; // state estimate
    private double[][] P;     // state covariance

    /**
     * Initialises the filter from the first observed box. Velocity is assumed to be zero;
     * position and size uncertainty start large so the first real measurement dominates.
     *
     * @param box the first observed bounding box
     */
    public KalmanBox(Box box) {
        x = boxToState(box);
        P = buildInitialCovariance();
    }

    /** Returns the current predicted box (derived from the state estimate). */
    public Box predictedBox() {
        return stateToBox(x);
    }

    /**
     * Advances the state estimate one frame forward without incorporating a new measurement.
     * Call once per frame before matching, even for frames where the track is not observed.
     */
    public void predict() {
        // x̂ = F · x
        double[] xPred = matVec(F, x);
        // P = F · P · Fᵀ + Q
        double[][] FP = matMat(F, P);
        double[][] FPFt = matMat(FP, transpose(F));
        double[][] PPred = matAdd(FPFt, Q);
        System.arraycopy(xPred, 0, x, 0, STATE_DIM);
        P = PPred;
    }

    /**
     * Corrects the state estimate with a new bounding-box observation.
     *
     * @param box the observed bounding box for this frame
     */
    public void update(Box box) {
        double[] z = new double[]{
            box.x() + box.width()  / 2.0,
            box.y() + box.height() / 2.0,
            (double) box.width(),
            (double) box.height()
        };

        // S = H · P · Hᵀ + R
        double[][] HP   = matMat(H, P);
        double[][] HPHt = matMat(HP, transpose(H));
        double[][] S    = matAdd(HPHt, R);

        // K = P · Hᵀ · S⁻¹
        double[][] PHt  = matMat(P, transpose(H));
        double[][] Sinv = invert4(S);
        double[][] K    = matMat(PHt, Sinv);

        // y = z − H · x
        double[] Hx = matVec(H, x);
        double[] y  = new double[MEAS_DIM];
        for (int i = 0; i < MEAS_DIM; i++) y[i] = z[i] - Hx[i];

        // x = x + K · y
        double[] Ky = matVec(K, y);
        for (int i = 0; i < STATE_DIM; i++) x[i] += Ky[i];

        // P = (I − K · H) · P
        double[][] KH    = matMat(K, H);
        double[][] IminusKH = new double[STATE_DIM][STATE_DIM];
        for (int r = 0; r < STATE_DIM; r++) {
            for (int c = 0; c < STATE_DIM; c++) {
                IminusKH[r][c] = (r == c ? 1.0 : 0.0) - KH[r][c];
            }
        }
        P = matMat(IminusKH, P);
    }

    // ── Matrix builders ──────────────────────────────────────────────────────

    private static double[][] buildF() {
        double[][] f = identity(STATE_DIM);
        // upper-right 4×4 block: position += velocity
        for (int i = 0; i < 4; i++) f[i][i + 4] = 1.0;
        return f;
    }

    private static double[][] buildH() {
        double[][] h = new double[MEAS_DIM][STATE_DIM];
        for (int i = 0; i < MEAS_DIM; i++) h[i][i] = 1.0;
        return h;
    }

    private static double[][] buildQ() {
        double[] diag = {1.0, 1.0, 1.0, 1.0, 0.01, 0.01, 0.0001, 0.0001};
        return diagonal(diag);
    }

    private static double[][] buildR() {
        double[] diag = {1.0, 1.0, 10.0, 10.0};
        return diagonal(diag);
    }

    private static double[][] buildInitialCovariance() {
        double[] diag = {10.0, 10.0, 10.0, 10.0, 1000.0, 1000.0, 1000.0, 1000.0};
        return diagonal(diag);
    }

    // ── Coordinate conversions ────────────────────────────────────────────────

    private static double[] boxToState(Box b) {
        return new double[]{
            b.x() + b.width()  / 2.0,
            b.y() + b.height() / 2.0,
            (double) b.width(),
            (double) b.height(),
            0.0, 0.0, 0.0, 0.0
        };
    }

    private static Box stateToBox(double[] s) {
        int w = Math.max(1, (int) Math.round(s[2]));
        int h = Math.max(1, (int) Math.round(s[3]));
        int x = (int) Math.round(s[0] - w / 2.0);
        int y = (int) Math.round(s[1] - h / 2.0);
        return new Box(x, y, w, h);
    }

    // ── Fixed-size matrix / vector helpers ───────────────────────────────────

    private static double[][] identity(int n) {
        double[][] m = new double[n][n];
        for (int i = 0; i < n; i++) m[i][i] = 1.0;
        return m;
    }

    private static double[][] diagonal(double[] d) {
        double[][] m = new double[d.length][d.length];
        for (int i = 0; i < d.length; i++) m[i][i] = d[i];
        return m;
    }

    private static double[][] transpose(double[][] a) {
        int r = a.length, c = a[0].length;
        double[][] t = new double[c][r];
        for (int i = 0; i < r; i++)
            for (int j = 0; j < c; j++)
                t[j][i] = a[i][j];
        return t;
    }

    private static double[] matVec(double[][] a, double[] v) {
        double[] r = new double[a.length];
        for (int i = 0; i < a.length; i++)
            for (int j = 0; j < v.length; j++)
                r[i] += a[i][j] * v[j];
        return r;
    }

    private static double[][] matMat(double[][] a, double[][] b) {
        int r = a.length, m = b.length, c = b[0].length;
        double[][] result = new double[r][c];
        for (int i = 0; i < r; i++)
            for (int k = 0; k < m; k++)
                for (int j = 0; j < c; j++)
                    result[i][j] += a[i][k] * b[k][j];
        return result;
    }

    private static double[][] matAdd(double[][] a, double[][] b) {
        int r = a.length, c = a[0].length;
        double[][] result = new double[r][c];
        for (int i = 0; i < r; i++)
            for (int j = 0; j < c; j++)
                result[i][j] = a[i][j] + b[i][j];
        return result;
    }

    /**
     * Inverts a 4×4 matrix using cofactor expansion. This is called once per update and the
     * matrix is small, so there is no need for a general-purpose solver.
     *
     * @throws ArithmeticException when the matrix is singular (det ≈ 0)
     */
    private static double[][] invert4(double[][] m) {
        double det = det4(m);
        if (Math.abs(det) < 1e-15) throw new ArithmeticException("singular 4×4 matrix in Kalman update");
        double[][] adj = adjugate4(m);
        double[][] inv = new double[4][4];
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 4; j++)
                inv[i][j] = adj[i][j] / det;
        return inv;
    }

    private static double det4(double[][] m) {
        double det = 0;
        for (int j = 0; j < 4; j++) {
            det += (j % 2 == 0 ? 1 : -1) * m[0][j] * det3(minor(m, 0, j));
        }
        return det;
    }

    private static double det3(double[][] m) {
        return m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1])
             - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
             + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
    }

    private static double[][] minor(double[][] m, int skipRow, int skipCol) {
        int n = m.length - 1;
        double[][] result = new double[n][n];
        int ri = 0;
        for (int r = 0; r < m.length; r++) {
            if (r == skipRow) continue;
            int ci = 0;
            for (int c = 0; c < m[r].length; c++) {
                if (c == skipCol) continue;
                result[ri][ci++] = m[r][c];
            }
            ri++;
        }
        return result;
    }

    private static double[][] adjugate4(double[][] m) {
        double[][] cof = new double[4][4];
        for (int r = 0; r < 4; r++)
            for (int c = 0; c < 4; c++)
                cof[r][c] = ((r + c) % 2 == 0 ? 1 : -1) * det3(minor(m, r, c));
        return transpose(cof);
    }
}

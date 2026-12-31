package tools.archers.smpcore.worn;

/**
 * Which way other players' games draw somebody's body. The server never says: each game works it out from the steps
 * and head turns it hears about, so this repeats the game's own calculation (LivingEntity.tick and tickHeadTurn,
 * InterpolationHandler, HumanoidModel.setupAttackAnimation) on what the server sends. Angles are in degrees.
 */
final class ClientBody implements Cloneable {
    /** Another player's game spreads what it hears over this many ticks. */
    static final int GLIDE_TICKS = 3;
    private static final float MOST_HEAD_TURN = 50;
    private static final float SWING_TWIST = (float) Math.toDegrees(0.2);

    /** How many ticks this game takes to follow what it hears. */
    private final int glideTicks;
    private double x, y, z;
    private float look;
    private float body;
    private double toX, toY, toZ;
    private float toLook;
    private int glide;
    private int swing = -1;
    private int swingTicks;
    private float twist;

    ClientBody(int glideTicks, double x, double y, double z, float look) {
        this.glideTicks = glideTicks;
        appear(x, y, z, look);
    }

    /** Somebody's game starts showing the player: the body faces the way the head does. */
    void appear(double x, double y, double z, float look) {
        this.x = toX = x;
        this.y = toY = y;
        this.z = toZ = z;
        this.look = toLook = body = look;
        glide = 0;
    }

    /** The server tells others where the player is and looks. */
    void hear(double x, double y, double z, float look) {
        if (x == toX && y == toY && z == toZ && look == toLook) return;
        toX = x;
        toY = y;
        toZ = z;
        toLook = look;
        glide = glideTicks;
    }

    /** The player swings an arm, which turns the body to where they look and twists it. */
    void swing(int ticks, boolean leftArm) {
        if (swing >= 1 && swing - 1 < swingTicks / 2) return;
        swing = 0;
        swingTicks = ticks;
        twist = leftArm ? -SWING_TWIST : SWING_TWIST;
    }

    boolean swinging() {
        return swing >= 0;
    }

    /** One tick of the other player's game. {@code swing} counts the ticks since the swing began, the first of which still shows no movement. */
    void tick() {
        double stepX = 0, stepZ = 0;
        if (glide > 0) {
            stepX = (toX - x) / glide;
            stepZ = (toZ - z) / glide;
            x += stepX;
            y += (toY - y) / glide;
            z += stepZ;
            look += wrap(toLook - look) / glide;
            glide--;
        }
        if (swing >= 0 && ++swing > swingTicks) swing = -1;
        float to = body;
        if ((float) (stepX * stepX + stepZ * stepZ) > 0.0025000002f) {
            float way = (float) Math.toDegrees(Math.atan2(stepZ, stepX)) - 90;
            float off = Math.abs(wrap(look) - way);
            to = 95 < off && off < 265 ? way - 180 : way;
        }
        if (swing > 1) to = look;
        body += wrap(to - body) * 0.3f;
        float head = wrap(look - body);
        if (Math.abs(head) > MOST_HEAD_TURN) body += head - Math.signum(head) * MOST_HEAD_TURN;
    }

    /** The way the body is turned, without the twist of a swing. */
    float facing() {
        return body;
    }

    /** The way the body is drawn after the last tick. */
    float yaw() {
        float share = swing > 1 ? (swing - 1f) / swingTicks : 0;
        return body + (float) Math.sin(Math.sqrt(share) * 2 * Math.PI) * twist;
    }

    /** The way it will be drawn some ticks from now, if nothing new is heard. */
    float yawIn(int ticks) {
        ClientBody later = clone();
        for (int i = 0; i < ticks; i++) later.tick();
        return later.yaw();
    }

    @Override
    protected ClientBody clone() {
        try {
            return (ClientBody) super.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }

    static float wrap(float degrees) {
        return (float) (degrees - 360 * Math.floor((degrees + 180) / 360));
    }

    /** Angles travel as one byte, so others see them in steps of 1.4 degrees. */
    static float sent(float degrees) {
        return (byte) Math.floor(degrees * 256 / 360) * 360 / 256f;
    }
}

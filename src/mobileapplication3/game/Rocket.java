// SPDX-License-Identifier: GPL-3.0-or-later

package mobileapplication3.game;

import at.emini.physics2D.Body;
import at.emini.physics2D.Contact;
import at.emini.physics2D.Shape;
import at.emini.physics2D.util.FXUtil;
import at.emini.physics2D.util.FXVector;
import mobileapplication3.platform.Mathh;
import mobileapplication3.platform.ui.Graphics;
import mobileapplication3.ui.GraphicsUtils;

/**
 * Rocket booster pickup for the car ("машинка с ракетным двигателем").
 * - boost duration: {@link #BOOST_MS} (2.5 s)
 * - recharge time after use: {@link #RECHARGE_MS} (5 s)
 *
 * The rocket is spawned in endless mode every {@link #SPAWN_POINTS_PERIOD} points.
 * When the car touches it, the rocket attaches to the car and can be launched by
 * pressing the R key or double-tapping the screen while driving.
 *
 * @author vipaol
 */
public class Rocket {
    public static final int BOOST_MS = 2500;
    public static final int RECHARGE_MS = 5000;
    public static final int SPAWN_POINTS_PERIOD = 25;

    public static final int STATE_NONE = 0;     // no rocket picked up yet
    public static final int STATE_READY = 1;    // attached & ready to launch
    public static final int STATE_ACTIVE = 2;   // boosting
    public static final int STATE_RECHARGE = 3; // cooling down

    private static final int BODY_LENGTH = 90;
    private static final int BODY_RADIUS = 26;
    private static final int ATTACH_X = -170;  // relative to the car body center
    private static final int ATTACH_Y = 40;

    private final GraphicsWorld w;

    public Body body;               // free pickup body (null when not spawned / already taken)
    public boolean attached = false;
    public int state = STATE_NONE;
    public long boostEndTime = 0;
    public long rechargeEndTime = 0;

    public Rocket(GraphicsWorld w) {
        this.w = w;
    }

    public boolean isFree() {
        return body != null;
    }

    /** Spawns a free rocket pickup ahead of the world generator's frontier */
    public void spawn(int x, int y) {
        if (body != null || attached) {
            return;
        }
        Shape shape = Shape.createRegularPolygon(BODY_RADIUS, 8);
        shape.setMass(1);
        shape.setElasticity(40);
        shape.setFriction(10);
        shape.correctCentroid();
        MUserData data = new MUserData();
        data.setColor(0xff4422);
        data.setColorStroke(0xffaa66);
        body = new Body(x, y, shape, true);
        body.setUserData(data);
        body.setRotatable(true);
        w.addBody(body);
    }

    /** Called from the physics tick loop: picks up the rocket when the car touches it */
    public void checkPickup(Contact[][] carContacts) {
        if (body == null || attached) {
            return;
        }
        for (int i = 0; i < carContacts.length; i++) {
            Contact[] contacts = carContacts[i];
            for (int j = 0; j < contacts.length && contacts[j] != null; j++) {
                Contact c = contacts[j];
                Body other = (c.body1() == body) ? c.body2() : c.body1();
                if (other == w.carbody || other == w.leftWheel || other == w.rightWheel) {
                    attach();
                    return;
                }
            }
        }
    }

    private void attach() {
        w.removeBody(body);
        body = null;
        attached = true;
        state = STATE_READY;
    }

    /** Launches the rocket if it's ready. Returns true if the launch succeeded */
    public boolean tryLaunch() {
        if (!attached || state != STATE_READY) {
            return false;
        }
        state = STATE_ACTIVE;
        boostEndTime = System.currentTimeMillis() + BOOST_MS;
        return true;
    }

    /** Ticks timers and applies the boost force. Must be called once per physics iteration */
    public void tickPhysics(long now, FXVector bufVec, int tickTime) {
        if (!attached) {
            return;
        }
        if (state == STATE_ACTIVE) {
            if (now > boostEndTime) {
                endBoost();
                return;
            }
            // thrust along the car's forward direction, scaled by the timestep
            int rotDeg = (int) (w.carbody.rotation2FX() * 360L / FXUtil.TWO_PI_2FX);
            int force = 220 * tickTime / GameplayCanvas.TICK_DURATION;
            bufVec.xFX = FXUtil.toFX(Mathh.cos(rotDeg) * force / 1000);
            bufVec.yFX = FXUtil.toFX(Mathh.sin(rotDeg) * force / 1000);
            w.carbody.applyMomentum(bufVec);
            // slight nose-up torque for a nicer launch feel
            w.carbody.applyTorque(-convertByTimestep(now, 30000000));
        } else if (state == STATE_RECHARGE) {
            if (now > rechargeEndTime) {
                state = STATE_READY;
            }
        }
    }

    private void endBoost() {
        state = STATE_RECHARGE;
        rechargeEndTime = System.currentTimeMillis() + RECHARGE_MS;
    }

    private int convertByTimestep(long now, int valueInDefaultTimestep) {
        return valueInDefaultTimestep / TICK_REFERENCE_MS;
    }

    private static final int TICK_REFERENCE_MS = 50;

    /** Removes the rocket (on restart) */
    public void reset() {
        if (body != null) {
            w.removeBody(body);
            body = null;
        }
        attached = false;
        state = STATE_NONE;
    }

    /** Draws the attached rocket and its flame, plus the HUD indicator */
    public void drawCarRocket(Graphics g) {
        if (!attached) {
            return;
        }

        int px = w.xToPX(w.carX + ATTACH_X, w.carY + ATTACH_Y);
        int py = w.yToPX(w.carX + ATTACH_X, w.carY + ATTACH_Y);
        int r = BODY_RADIUS * 1000 / w.zoomOut;
        int rotDeg = (int) (w.carbody.rotation2FX() * 360L / FXUtil.TWO_PI_2FX);

        // flame behind the nozzle while boosting
        if (state == STATE_ACTIVE) {
            long now = System.currentTimeMillis();
            int flicker = 700 + 300 * Mathh.sin((int) (now % 1000));
            int flameLen = (r * 5 + r * flicker / 250) * 1000 / w.zoomOut;
            int backDeg = rotDeg + 180;
            int tipX = px + Mathh.cos(backDeg) * flameLen / 1000;
            int tipY = py + Mathh.sin(backDeg) * flameLen / 1000;
            int w1 = r * 3 / 4;
            int sideDeg1 = backDeg + 90, sideDeg2 = backDeg - 90;
            g.setColor(GraphicsUtils.dimColor(0xffcc33, 220));
            g.fillTriangle(
                    px + Mathh.cos(sideDeg1) * w1 / 1000, py + Mathh.sin(sideDeg1) * w1 / 1000,
                    px + Mathh.cos(sideDeg2) * w1 / 1000, py + Mathh.sin(sideDeg2) * w1 / 1000,
                    tipX, tipY);
            g.setColor(0xffffff);
            g.fillArc(px - r / 2, py - r / 2, r, r, 0, 360);
        }

        // rocket body
        g.setColor(0xff4422);
        g.fillArc(px - r, py - r, r * 2, r * 2, 0, 360);
        g.setColor(0xffaa66);
        g.drawArc(px - r, py - r, r * 2, r * 2, 0, 360, Math.max(1, r / 4), w.zoomOut, true, true, false);
        // nose cone pointing forward
        int noseLen = r * 2;
        int nx = px + Mathh.cos(rotDeg) * (r + noseLen) / 1000;
        int ny = py + Mathh.sin(rotDeg) * (r + noseLen) / 1000;
        int bw = r * 3 / 4;
        g.setColor(0xffddcc);
        g.fillTriangle(
                px + Mathh.cos(rotDeg + 90) * bw / 1000, py + Mathh.sin(rotDeg + 90) * bw / 1000,
                px + Mathh.cos(rotDeg - 90) * bw / 1000, py + Mathh.sin(rotDeg - 90) * bw / 1000,
                nx, ny);
    }

    /** Small HUD icon showing the rocket state, drawn at (x, y) with height h */
    public void drawHudIcon(Graphics g, int x, int y, int h) {
        if (!attached) {
            return;
        }
        int wpx = h * 5 / 4;
        int color;
        switch (state) {
            case STATE_ACTIVE:
                color = 0xffcc33;
                break;
            case STATE_READY:
                color = 0x44ff44;
                break;
            default:
                color = 0x888888;
                break;
        }

        g.setColor(GraphicsUtils.dimColor(color, 220));
        g.fillRoundRect(x, y, wpx, h, h / 3, h / 3);

        if (state == STATE_RECHARGE) {
            long now = System.currentTimeMillis();
            int remaining = (int) Math.max(0, rechargeEndTime - now);
            int doneW = (wpx - 4) * (RECHARGE_MS - remaining) / RECHARGE_MS;
            g.setColor(0xdddddd);
            g.fillRect(x + 2, y + 2, doneW, h - 4);
        }

        g.setColor(0x201010);
        int cx = x + wpx / 2;
        int cy = y + h / 2;
        int rr = h / 3;
        g.fillTriangle(cx - rr, cy + rr, cx + rr, cy + rr, cx, cy - rr);
    }

    public String getHintText() {
        switch (state) {
            case STATE_READY:
                return "ROCKET READY";
            case STATE_ACTIVE:
                return "BOOST!";
            case STATE_RECHARGE:
                return "RECHARGING";
            default:
                return null;
        }
    }
}

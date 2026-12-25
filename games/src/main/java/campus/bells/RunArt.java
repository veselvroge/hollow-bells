package campus.bells;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack;
import com.badlogic.gdx.utils.Align;

import java.util.Map;

import static campus.bells.DungeonRun.*;
import static campus.bells.Scene.*;

final class RunArt {
    private static final Color DARK = color("191b1d"), EDGE = color("392f2a"), TRACE = color("a78b6340");
    private static final Color LOCKED = color("ac6552"), OPEN = color("a1c8b3"), GLASS = color("162221b5");
    private static final Color FROZEN = color("abd4fe"), HAZARD = color("f8996e");
    private final Scene s;
    private final Rectangle roomBounds = new Rectangle(LEFT, BOTTOM, RIGHT - LEFT, TOP - BOTTOM);
    private final Rectangle pulseScissor = new Rectangle();
    private final Color burstFill = color("f07831"), burstGlow = color("ff9b42"), burstEdge = color("ffe2a1");
    private final Color effectGlow = new Color(), effectEdge = new Color();

    RunArt(Scene scene) { s = scene; }

    void draw(DungeonRun run, RunInput input, boolean mobile) {
        s.fill();
        room(run);
        portals(run);
        abilityEffects(run);
        for (DungeonRun.Hazard hazard : run.hazards) hazard(hazard);
        for (DungeonRun.Pillar pillar : run.pillars) pillar(pillar, run.stage());
        for (DungeonRun.Enemy enemy : run.enemies) enemy(enemy, run.time, run.roomTime < run.wakeAt);
        for (DungeonRun.Shot shot : run.shots) shot(shot);
        player(run);
        hud(run, input, mobile);
        s.end();

        s.batch.begin();
        uiText(run, mobile);
        s.batch.end();
    }

    private void abilityEffects(DungeonRun run) {
        boolean frozen = false;
        if (run.hero == Hero.FROST) {
            for (DungeonRun.Enemy enemy : run.enemies) {
                if (enemy.slow > 1) {
                    frozen = true;
                    break;
                }
            }
        }
        if (run.pulse <= 0 && run.shield <= 0 && !frozen) return;
        s.shapes.flush();
        s.viewport.calculateScissors(s.shapes.getTransformMatrix(), roomBounds, pulseScissor);
        if (!ScissorStack.pushScissors(pulseScissor)) return;
        try {
            switch (run.hero) {
                case LANTERN: lanternBurst(run); break;
                case NEEDLE: needleTrail(run); break;
                case FLINT: flintShield(run); break;
                case FROST: frostStorm(run); break;
                case CHOIR: choirWaves(run); break;
            }
        } finally {
            s.shapes.flush();
            ScissorStack.popScissors();
        }
    }

    private void lanternBurst(DungeonRun run) {
        float fade = MathUtils.clamp(run.pulse / LANTERN_PULSE_DURATION, 0, 1);
        float elapsed = 1 - fade;
        float x = run.pulsePoint.x, y = run.pulsePoint.y;
        // The illuminated ground and outer ring mark the actual damage footprint immediately.
        burstFill.a = .24f * fade;
        burstGlow.a = .40f * fade;
        burstEdge.a = .95f * Math.min(1, fade * 2.6f);
        s.disc(x, y, LANTERN_BURST_RADIUS, burstFill, 80);
        burstRing(x, y, LANTERN_BURST_RADIUS, 9, burstGlow);
        burstRing(x, y, LANTERN_BURST_RADIUS, 3, burstEdge);

        float waveRadius = LANTERN_BURST_RADIUS * MathUtils.clamp(elapsed / .38f, 0, 1);
        if (waveRadius > 4 && waveRadius < LANTERN_BURST_RADIUS) {
            burstEdge.a = .82f * fade;
            burstRing(x, y, waveRadius, 4, burstEdge);
        }
        burstEdge.a = .8f * fade;
        for (int i = 0; i < 20; i++) {
            float angle = i * MathUtils.PI2 / 20 + elapsed * .28f;
            float r = LANTERN_BURST_RADIUS * (.48f + .44f * Math.min(1, elapsed * 2.2f));
            s.diamond(x + r * MathUtils.cos(angle), y + r * MathUtils.sin(angle),
                2 + fade * 2, burstEdge);
        }
    }

    private void needleTrail(DungeonRun run) {
        float fade = MathUtils.clamp(run.pulse / NEEDLE_PULSE_DURATION, 0, 1);
        float startX = run.pulsePoint.x, startY = run.pulsePoint.y;
        float endX = run.dashTrailEnd.x, endY = run.dashTrailEnd.y;
        effectGlow.set(cached("4edbc5")).a = .26f * fade;
        effectEdge.set(cached("d4fff5")).a = .88f * fade;
        if (run.pulsePoint.dst2(run.dashTrailEnd) > 1) {
            s.stroke(startX, startY, endX, endY, 22 * fade + 2, effectGlow);
            s.stroke(startX, startY, endX, endY, 4, effectEdge);
            for (int i = 1; i <= 5; i++) {
                float factor = i / 6f;
                s.diamond(MathUtils.lerp(startX, endX, factor), MathUtils.lerp(startY, endY, factor),
                    (2 + i) * fade, effectEdge);
            }
        }
        float px = DungeonRun.x(run.player), py = DungeonRun.y(run.player);
        s.disc(px, py, 29, effectGlow, 36);
        burstRing(px, py, 29, 2.5f, effectEdge);
        for (int i = 0; i < 6; i++) {
            float angle = i * MathUtils.PI2 / 6 + run.time * 6;
            s.diamond(px + 24 * MathUtils.cos(angle), py + 24 * MathUtils.sin(angle), 3.5f, effectEdge);
        }
    }

    private void flintShield(DungeonRun run) {
        float x = DungeonRun.x(run.player), y = DungeonRun.y(run.player);
        float strength = Math.min(1, run.shield * 2);
        effectGlow.set(cached("f2a64b")).a = .22f * strength;
        effectEdge.set(cached("ffdf9a")).a = .93f * strength;
        s.disc(x, y, 36, effectGlow, 6);
        for (int i = 0; i < 6; i++) {
            float a = i * MathUtils.PI2 / 6, b = (i + 1) * MathUtils.PI2 / 6;
            s.stroke(x + 36 * MathUtils.cos(a), y + 36 * MathUtils.sin(a),
                x + 36 * MathUtils.cos(b), y + 36 * MathUtils.sin(b), 3, effectEdge);
            float angle = a + run.time * 1.8f;
            s.diamond(x + 29 * MathUtils.cos(angle), y + 29 * MathUtils.sin(angle), 4, effectEdge);
        }
        if (run.pulse > 0) {
            float fade = run.pulse / FLINT_PULSE_DURATION;
            effectEdge.a = .75f * fade;
            burstRing(x, y, 36 + 28 * (1 - fade), 3.5f, effectEdge);
        }
    }

    private void frostStorm(DungeonRun run) {
        if (run.pulse > 0) {
            float fade = run.pulse / FROST_PULSE_DURATION;
            float x = run.pulsePoint.x, y = run.pulsePoint.y;
            effectGlow.set(cached("8dc9f5")).a = .20f * fade;
            effectEdge.set(cached("c8eaff")).a = .87f * fade;
            s.rect(LEFT, BOTTOM, RIGHT - LEFT, TOP - BOTTOM, effectGlow);
            float wave = 10 + 720 * (1 - fade);
            burstRing(x, y, wave, 4, effectEdge);
        }
        for (DungeonRun.Enemy enemy : run.enemies) {
            if (enemy.slow <= 1) continue;
            float x = DungeonRun.x(enemy.body), y = DungeonRun.y(enemy.body);
            float radius = enemy.radius + 14;
            effectGlow.set(cached("8dc9f5")).a = .36f;
            effectEdge.set(cached("e0f6ff")).a = .92f;
            s.disc(x, y, radius, effectGlow, 24);
            burstRing(x, y, radius, 2.5f, effectEdge);
            for (int i = 0; i < 6; i++) {
                float angle = i * MathUtils.PI2 / 6;
                float dx = MathUtils.cos(angle), dy = MathUtils.sin(angle);
                s.stroke(x + dx * enemy.radius, y + dy * enemy.radius,
                    x + dx * (radius + 5), y + dy * (radius + 5), 2.4f, effectEdge);
                s.diamond(x + dx * radius, y + dy * radius, 4, effectEdge);
            }
        }
    }

    private void choirWaves(DungeonRun run) {
        float fade = MathUtils.clamp(run.pulse / CHOIR_PULSE_DURATION, 0, 1);
        float elapsed = 1 - fade;
        float x = run.pulsePoint.x, y = run.pulsePoint.y;
        effectGlow.set(cached("bb8bf2")).a = .34f * fade;
        effectEdge.set(cached("efd7ff")).a = .91f * fade;
        float radius = 26 + 240 * elapsed;
        burstRing(x, y, radius, 8, effectGlow);
        burstRing(x, y, radius, 3, effectEdge);
        burstRing(x, y, Math.max(10, radius - 24), 2, effectEdge);
        for (int i = 0; i < 12; i++) {
            float angle = i * MathUtils.PI2 / 12;
            s.diamond(x + radius * MathUtils.cos(angle), y + radius * MathUtils.sin(angle),
                2 + 4 * fade, effectEdge);
        }
        if (run.choirHealed) {
            float px = DungeonRun.x(run.player), py = DungeonRun.y(run.player) + 33 + 17 * elapsed;
            effectGlow.set(cached("9fe6bf")).a = .35f * fade;
            effectEdge.set(cached("d9ffdf")).a = fade;
            s.disc(px, py, 14, effectGlow, 20);
            s.rect(px - 3, py - 9, 6, 18, effectEdge);
            s.rect(px - 9, py - 3, 18, 6, effectEdge);
        }
    }

    private void burstRing(float x, float y, float radius, float thickness, Color tint) {
        float inner = radius - thickness;
        int segments = radius >= 90 ? 80 : 32;
        for (int i = 0; i < segments; i++) {
            float a = i * MathUtils.PI2 / segments, b = (i + 1) * MathUtils.PI2 / segments;
            float ax = MathUtils.cos(a), ay = MathUtils.sin(a);
            float bx = MathUtils.cos(b), by = MathUtils.sin(b);
            s.triangle(x + radius * ax, y + radius * ay, x + radius * bx, y + radius * by,
                x + inner * ax, y + inner * ay, tint);
            s.triangle(x + inner * ax, y + inner * ay, x + radius * bx, y + radius * by,
                x + inner * bx, y + inner * by, tint);
        }
    }

    private void room(DungeonRun run) {
        Floor stage = run.stage();
        Color floor = cached(stage.ground);
        Color tile = cached(stage.tile);
        Color wall = cached(stage.wall);
        s.rect(0, 0, WIDTH, HEIGHT, INK);
        s.rect(LEFT - 17, BOTTOM - 14, RIGHT - LEFT + 34, TOP - BOTTOM + 31, EDGE);
        s.rect(LEFT - 12, BOTTOM - 10, RIGHT - LEFT + 24, TOP - BOTTOM + 25, wall);
        s.rect(LEFT, BOTTOM, RIGHT - LEFT, TOP - BOTTOM, floor);
        int seed = (int) run.room.seed;
        float tileWidth = (RIGHT - LEFT) / 21;
        float tileHeight = (TOP - BOTTOM) / 10;
        for (int iy = 0; iy < 10; iy++) {
            for (int ix = 0; ix < 21; ix++) {
                float px = LEFT + 1 + ix * tileWidth;
                float py = BOTTOM + 1 + iy * tileHeight;
                int shade = hash(seed + 317 * ix + 97 * iy);
                if ((shade & 7) < 3) s.rect(px, py, tileWidth - 1.6f, tileHeight - 1.6f, tile);
                if ((shade & 7) == 1) {
                    float dx = (shade >>> 8) % 20;
                    s.stroke(px + dx, py + 11, px + dx + 8, py + 14, 1, TRACE);
                    s.rect(px + dx + 10, py + 15, 2, 1, TRACE);
                }
            }
        }
        s.rect(LEFT, TOP - 13, RIGHT - LEFT, 13, SHADOW);
        s.rect(LEFT, BOTTOM, RIGHT - LEFT, 7, SHADOW);
        for (int i = 0; i < 13; i++) {
            float px = LEFT + 26 + i * (RIGHT - LEFT - 62) / 12;
            s.rect(px, TOP + 1, 2, 13, EDGE);
            if (i % 3 == 0) {
                fire(px + 10, TOP + 1, run.time + i);
                fire(px + 10, BOTTOM + 3, run.time + i + 2);
            }
        }
        for (DungeonMap.Dir dir : run.room.doors.keySet()) door(dir, run.room.cleared);
        if (run.room.kind == DungeonMap.Kind.BOSS) floorSeal(CX, CY, run.room.cleared ? MOSS : TRACE);
        if (run.room.kind == DungeonMap.Kind.ENTRY) floorSeal(CX, CY, TRACE);
    }

    private void door(DungeonMap.Dir direction, boolean open) {
        float cx = CX + direction.dx * (RIGHT - LEFT) / 2;
        float cy = CY + direction.dy * (TOP - BOTTOM) / 2;
        boolean vertical = direction.dx != 0;
        float w = vertical ? 32 : 82, h = vertical ? 82 : 29;
        s.frame(cx - w / 2, cy - h / 2, w, h, open ? MOSS : LOCKED, INK);
        for (int i = -2; i <= 2; i++) {
            if (open) {
                if (vertical) s.rect(cx - 8, cy + i * 13, 16, 2, GLASS);
                else s.rect(cx + i * 13, cy - 6, 2, 12, GLASS);
            } else {
                if (vertical) s.rect(cx - 14, cy + i * 15, 28, 3, LOCKED);
                else s.rect(cx + i * 15, cy - 12, 3, 25, LOCKED);
            }
        }
        s.diamond(cx - direction.dx * 27, cy - direction.dy * 23, open ? 5 : 3, open ? OPEN : RED);
    }

    private void fire(float x, float y, float t) {
        float flicker = MathUtils.sin(t * 9) * 2.5f;
        s.disc(x, y, 22 + flicker, cached("f2913521"), 22);
        s.disc(x, y, 12, cached("e996442d"), 18);
        s.triangle(x - 4, y - 2, x + 5, y - 2, x + flicker, y + 10, GOLD);
        s.disc(x, y + 1, 3, PAPER, 10);
    }

    private void floorSeal(float x, float y, Color tint) {
        for (int i = 0; i < 12; i++) {
            float angle = i * MathUtils.PI2 / 12;
            float dx = MathUtils.cos(angle), dy = MathUtils.sin(angle);
            s.stroke(x + 43 * dx, y + 43 * dy, x + 50 * dx, y + 50 * dy, 2, tint);
        }
        s.stroke(x - 31, y, x + 31, y, 1, tint);
        s.stroke(x, y - 31, x, y + 31, 1, tint);
    }

    private void pillar(DungeonRun.Pillar pillar, Floor floor) {
        float x = pillar.x, y = pillar.y, h = pillar.half;
        s.rect(x - h + 8, y - h - 8, 2 * h, 2 * h, SHADOW);
        s.frame(x - h, y - h, 2 * h, 2 * h, INK, cached(floor.wall));
        s.rect(x - h + 4, y + h - 6, 2 * h - 8, 3, LINE);
        s.rect(x - h + 4, y - h + 4, 3, 2 * h - 10, cached(floor.ground));
        s.diamond(x, y, h * .49f, EDGE);
        s.diamond(x, y, h * .23f, TRACE);
    }

    private void portals(DungeonRun run) {
        if (run.room.kind == DungeonMap.Kind.TREASURE && !run.room.looted) {
            pedestal(CX, CY, run.room.reward, run.time);
        }
        if (run.room.kind == DungeonMap.Kind.SHOP) {
            s.frame(CX - 33, CY - 28, 66, 32, LINE, EDGE);
            fire(CX, CY - 7, run.time);
            for (int i = 0; i < run.room.offers.size(); i++) {
                DungeonMap.Offer offer = run.room.offers.get(i);
                if (offer.sold) s.frame(shopX(i) - 24, shopY(i) - 16, 48, 27, LINE, EDGE);
                else pedestal(shopX(i), shopY(i), offer.item, run.time + i);
            }
        }
        if (run.room.kind == DungeonMap.Kind.BOSS && run.room.cleared) {
            s.disc(CX, CY, 40 + MathUtils.sin(run.time * 4) * 3, cached("84d4ba44"), 8);
            s.disc(CX, CY, 28, MOSS, 8);
            s.disc(CX, CY, 24, INK, 8);
            for (int i = 0; i < 3; i++) s.rect(CX - 13 + i * 4, CY + 6 - i * 7, 26 - i * 8, 3, MOSS);
        }
    }

    private void hazard(DungeonRun.Hazard hazard) {
        boolean active = hazard.delay <= 0;
        Color fill = active ? cached("ec7444a6") : cached("df79412d");
        Color edge = active ? PAPER : HAZARD;
        float fraction = active ? 1 : 1 - hazard.delay / hazard.warning;
        float x = hazard.x, y = hazard.y, w = hazard.halfWidth, h = hazard.halfHeight;
        if (hazard.innerRadius > 0) {
            burstRing(x, y, w, w - hazard.innerRadius, fill);
            burstRing(x, y, w, 3, edge);
            burstRing(x, y, hazard.innerRadius + 2, 2, edge);
            if (!active) {
                float progressRadius = MathUtils.lerp(hazard.innerRadius + 2, w, fraction);
                burstRing(x, y, progressRadius, 2, edge);
            }
        } else if (hazard.round) {
            s.disc(x, y, w, fill, 34);
            for (int i = 0; i < 24; i++) {
                float a = i * MathUtils.PI2 / 24, b = (i + .76f) * MathUtils.PI2 / 24;
                s.stroke(x + w * MathUtils.cos(a), y + w * MathUtils.sin(a),
                    x + w * MathUtils.cos(b), y + w * MathUtils.sin(b), 2f, edge);
            }
            s.diamond(x, y, 4 + 8 * fraction, edge);
        } else {
            s.rect(x - w, y - h, 2 * w, 2 * h, fill);
            s.rect(x - w, y - h, 2 * w, 2, edge);
            s.rect(x - w, y + h - 2, 2 * w, 2, edge);
            s.rect(x - w, y - h, 2, 2 * h, edge);
            s.rect(x + w - 2, y - h, 2, 2 * h, edge);
            if (w < h) s.rect(x - 1, y - h, 2, 2 * h * fraction, edge);
            else s.rect(x - w, y - 1, 2 * w * fraction, 2, edge);
        }
    }

    private void pedestal(float x, float y, DungeonMap.Item item, float t) {
        Color tint = cached(item.color);
        s.oval(x, y - 9, 69, 24, SHADOW);
        s.frame(x - 24, y - 16, 48, 27, LINE, EDGE);
        s.stroke(x - 22, y + 9, x + 22, y + 9, 2, tint);
        float rise = MathUtils.sin(t * 4) * 4;
        s.disc(x, y + 21 + rise, 22, cached("efbd7230"), 16);
        if (item == DungeonMap.Item.POTION) {
            s.rect(x - 3, y + 21 + rise, 6, 10, tint);
            s.rect(x - 4, y + 29 + rise, 8, 3, GOLD);
            s.disc(x, y + 20 + rise, 8, tint, 9);
        } else {
            s.diamond(x, y + 21 + rise, 12, tint);
            s.diamond(x - 2, y + 24 + rise, 4, PAPER);
        }
    }

    void hero(Hero hero, float x, float y, float size, float facing, float phase) {
        float r = size;
        Color primary = cached(hero.color);
        s.oval(x, y - r * .8f, r * 2.15f, r * .85f, SHADOW);
        y += MathUtils.sin(phase * 9) * r * .045f;
        float turn = MathUtils.clamp(facing, -1, 1);
        float side = turn < 0 ? -1 : 1;
        float torsoX = x + r * .27f * turn;
        float headX = x + r * .12f * turn;
        float eyeX = headX + r * .15f * turn;
        s.triangle(x - r * .98f * side, y - r * .59f, x + r * .89f * side, y - r * .59f, torsoX, y + r * .95f, INK);
        s.triangle(x - r * .71f * side, y - r * .52f, x + r * .69f * side, y - r * .52f, torsoX, y + r * .69f, primary);
        s.triangle(x - r * .4f * side, y - r * .56f, x + r * .17f * side, y - r * .56f,
            torsoX - r * .04f * side, y + r * .5f, EDGE);
        s.disc(headX, y + r * .46f, r * .71f, INK, 18);
        s.disc(headX, y + r * .47f, r * .60f, primary, hero == Hero.FLINT ? 6 : 13);
        s.oval(eyeX, y + r * .39f, r * .85f, r * .57f, INK);
        s.disc(eyeX - r * .16f, y + r * .43f, r * .09f, PAPER, 8);
        s.disc(eyeX + r * .16f, y + r * .43f, r * .09f, PAPER, 8);
        switch (hero) {
            case LANTERN:
                s.diamond(torsoX + r * .85f * side, y - r * .1f, r * .28f, GOLD);
                break;
            case NEEDLE:
                s.triangle(headX - r * .57f * side, y + r * .76f, headX - r * .36f * side, y + r * 1.33f,
                    headX - r * .04f * side, y + r * .8f, primary);
                break;
            case FLINT:
                float shieldX = torsoX + r * .75f * side;
                s.disc(shieldX, y - r * .22f, r * .39f, primary, 6);
                s.disc(shieldX, y - r * .22f, r * .19f, EDGE, 6);
                break;
            case FROST:
                s.diamond(headX, y + r * 1.13f, r * .25f, PAPER);
                break;
            case CHOIR:
                s.oval(headX, y + r * 1.17f, r * 1.05f, r * .22f, primary);
                break;
        }
    }

    private void player(DungeonRun run) {
        float x = DungeonRun.x(run.player), y = DungeonRun.y(run.player);
        if (run.shield <= 0 && !run.room.cleared && run.roomTime < ENTRY_GRACE) {
            s.disc(x, y + 3, 24, cached("a1c8b34d"), 19);
        }
        if (run.immunity <= 0 || (int) (run.immunity * 18) % 2 == 0) {
            hero(run.hero, x, y + 2, 18, run.aim.x, run.time);
        }
        s.diamond(x + 29 * run.aim.x, y + 29 * run.aim.y, 3, cached(run.hero.color));
    }

    private void enemy(DungeonRun.Enemy enemy, float time, boolean waking) {
        float x = DungeonRun.x(enemy.body), y = DungeonRun.y(enemy.body), r = enemy.radius;
        s.oval(x + 5, y - r * .63f, r * 2.43f, r * 1.2f, SHADOW);
        Color tint;
        switch (enemy.breed) {
            case MITE: tint = cached("c27a6f"); break;
            case SENTRY: tint = cached("8aaf9f"); break;
            case RAM: tint = cached("d5945e"); break;
            case WISP: tint = cached("ad8cc5"); break;
            case KEEPER: tint = cached("b87f4c"); break;
            case ROOT: tint = cached("81a978"); break;
            case MIRROR: tint = cached("c4b0e8"); break;
            case HEART: tint = cached("8bb7cf"); break;
            default: tint = cached("b95362"); break;
        }
        if (enemy.hurt > 0) tint = PAPER;
        else if (enemy.slow > 0) tint = FROZEN;
        if (waking) {
            s.disc(x, y, r + 12, cached("e6a67449"), 17);
        } else if (enemy.spiralRemaining > 0) {
            Color glow = cached("eb8b534d"), edge = cached("ffd49e");
            s.disc(x, y, r + 16, glow, 32);
            for (int i = 0; i < 4; i++) {
                float angle = enemy.spiralAngle + i * MathUtils.PI2 / 4;
                float dx = MathUtils.cos(angle), dy = MathUtils.sin(angle);
                s.stroke(x + dx * r, y + dy * r, x + dx * (r + 22), y + dy * (r + 22), 3, edge);
                s.diamond(x + dx * (r + 22), y + dy * (r + 22), 4, edge);
            }
        } else if (enemy.timer < .35f && (enemy.breed.boss() || enemy.breed == DungeonRun.Breed.RAM)) {
            s.disc(x, y, r + 10 + MathUtils.sin(time * 19) * 3, cached("ee734759"), 18);
        }
        switch (enemy.breed) {
            case MITE:
                for (int i = -1; i <= 1; i++) {
                    float dy = i * r * .39f;
                    s.stroke(x - r * 1.25f, y + dy - 4, x, y + dy, 2.5f, tint);
                    s.stroke(x + r * 1.25f, y + dy - 4, x, y + dy, 2.5f, tint);
                }
                s.disc(x, y, r, tint, 10);
                break;
            case SENTRY:
                s.diamond(x, y, r * 1.29f, tint);
                s.diamond(x, y, r * .83f, INK);
                break;
            case RAM:
                s.disc(x, y, r, tint, 7);
                s.triangle(x - r, y + r * .46f, x - r * .43f, y + r * 1.38f, x - r * .24f, y, tint);
                s.triangle(x + r, y + r * .46f, x + r * .43f, y + r * 1.38f, x + r * .24f, y, tint);
                break;
            case WISP:
                s.disc(x, y + MathUtils.sin(time * 4) * 4, r + 7, cached("a697d54b"), 18);
                s.diamond(x, y, r + 2, tint);
                break;
            case KEEPER:
                s.disc(x, y + r * .25f, r * .85f, tint, 17);
                s.triangle(x - r * 1.12f, y - r * .66f, x + r * 1.12f, y - r * .66f, x, y + r, tint);
                s.rect(x - r * 1.1f, y - r * .67f, r * 2.2f, 5, GOLD);
                s.stroke(x, y + r * .56f, x - r * .28f, y - r * .46f, 4, EDGE);
                break;
            case ROOT:
                for (int i = 0; i < 7; i++) {
                    float a = i * MathUtils.PI2 / 7 + time * .24f;
                    float dx = MathUtils.cos(a), dy = MathUtils.sin(a);
                    s.stroke(x + dx * r * .50f, y + dy * r * .50f, x + dx * r * 1.45f, y + dy * r * 1.45f, 8, tint);
                    s.disc(x + dx * r * 1.4f, y + dy * r * 1.4f, 6, TRACE, 9);
                }
                s.disc(x, y, r, tint, 10);
                break;
            case MIRROR:
                s.diamond(x, y, r * 1.32f, tint);
                s.diamond(x, y, r * .95f, cached("423a62"));
                s.stroke(x - r * .57f, y - r * .64f, x + r * .62f, y + r * .59f, 4, PAPER);
                s.diamond(x - r * 1.02f, y + r * .34f, r * .32f, tint);
                s.diamond(x + r * 1.02f, y - r * .34f, r * .32f, tint);
                break;
            case HEART:
                float pulse = 1 + .12f * MathUtils.sin(time * 10);
                s.disc(x, y, r * 1.16f, cached("4b748ba0"), 18);
                s.disc(x - r * .31f, y + r * .23f, r * .57f * pulse, tint, 16);
                s.disc(x + r * .31f, y + r * .23f, r * .57f * pulse, tint, 16);
                s.triangle(x - r * .82f, y + r * .02f, x + r * .82f, y + r * .02f, x, y - r * pulse, tint);
                break;
            default:
                for (int i = 0; i < 8; i++) {
                    float a = i * MathUtils.PI2 / 8 + time * .5f;
                    s.diamond(x + MathUtils.cos(a) * r, y + MathUtils.sin(a) * r, 12, tint);
                }
                s.disc(x, y, r, tint, 8);
                s.disc(x, y, r * .69f, EDGE, 8);
                break;
        }
        s.oval(x, y + 1, r * 1.15f, r * .72f, INK);
        s.disc(x - r * .24f, y + r * .09f, r * .14f, GOLD, 13);
        s.disc(x + r * .24f, y + r * .09f, r * .14f, GOLD, 13);
        if (!enemy.breed.boss() && enemy.hp < enemy.maxHp) {
            s.rect(x - r, y - r - 8, r * 2, 3, DARK);
            s.rect(x - r, y - r - 8, r * 2 * enemy.hp / enemy.maxHp, 3, RED);
        }
    }

    private void shot(DungeonRun.Shot shot) {
        float x = DungeonRun.x(shot.body), y = DungeonRun.y(shot.body);
        Vector2 v = shot.body.getLinearVelocity();
        Color tint = shot.friendly ? cached(shot.color) : HAZARD;
        s.stroke(x, y, x - v.x * 2.3f, y - v.y * 2.3f, shot.radius, tint);
        s.disc(x, y, shot.radius * .85f, tint, 10);
        s.disc(x, y, shot.radius * .46f, PAPER, 9);
    }

    private void hud(DungeonRun run, RunInput input, boolean mobile) {
        float pitch = Math.min(11, 120f / run.maxHp);
        float width = Math.min(7, pitch * .8f);
        for (int i = 0; i < run.maxHp; i++) {
            float x = 25 + i * pitch;
            s.rect(x, 500, width, 14, i < run.hp ? RED : EDGE);
            if (i < run.hp) s.rect(x, 511, width, 3, HAZARD);
        }
        s.diamond(161, 506, 8, GOLD);
        float progress = MathUtils.clamp(1 - run.abilityLeft / run.hero.cooldown, 0, 1);
        s.frame(25, 476, 138, 6, LINE, EDGE);
        if (progress > 0) s.rect(26, 477, 136 * progress, 4, cached(run.hero.color));
        s.frame(RunInput.PAUSE_BUTTON.x, RunInput.PAUSE_BUTTON.y, RunInput.PAUSE_BUTTON.width,
            RunInput.PAUSE_BUTTON.height, LINE, PANEL);
        s.frame(RunInput.INVENTORY_BUTTON.x, RunInput.INVENTORY_BUTTON.y, RunInput.INVENTORY_BUTTON.width,
            RunInput.INVENTORY_BUTTON.height, LINE, PANEL);
        drawMap(run);
        if (!run.enemies.isEmpty() && run.enemies.get(0).breed.boss()) {
            DungeonRun.Enemy boss = run.enemies.get(0);
            s.frame(280, 47, 400, 9, LINE, EDGE);
            s.rect(282, 49, Math.max(0, boss.hp) / boss.maxHp * 396, 5, RED);
        }
        String prompt = run.prompt();
        if (!prompt.isEmpty()) s.frame(248, 20, 464, 40, LINE, PANEL);
        if (mobile) {
            stick(input.moveBase, input.moveHandle);
            stick(input.aimBase, input.aimHandle);
            s.frame(RunInput.ABILITY_BUTTON.x, RunInput.ABILITY_BUTTON.y, RunInput.ABILITY_BUTTON.width,
                RunInput.ABILITY_BUTTON.height, LINE, progress >= 1 ? cached("453728") : PANEL);
            if (!prompt.isEmpty()) s.rect(RunInput.USE_BUTTON, GOLD);
        }
        if (run.bannerTime > 0) {
            s.frame(234, 398, 492, 31, LINE, cached("161919e8"));
            if (run.nextWaveAt > 0) {
                float fraction = 1 - (run.nextWaveAt - run.roomTime) / WAVE_BREAK;
                s.rect(235, 399, 490 * MathUtils.clamp(fraction, 0, 1), 2, GOLD);
            }
        }
    }

    private void stick(Vector2 base, Vector2 handle) {
        s.disc(base.x, base.y, RunInput.STICK_RADIUS, cached("19191eaa"), 25);
        s.disc(base.x, base.y, RunInput.STICK_INNER_RADIUS, GLASS, 25);
        s.disc(handle.x, handle.y, 16, cached("bd9968b0"), 16);
        s.disc(handle.x, handle.y, 5, GOLD, 10);
    }

    private void drawMap(DungeonRun run) {
        int minX = 0, maxX = 0, minY = 0, maxY = 0;
        for (DungeonMap.Room room : run.map.rooms) {
            minX = Math.min(minX, room.x); maxX = Math.max(maxX, room.x);
            minY = Math.min(minY, room.y); maxY = Math.max(maxY, room.y);
        }
        float gap = Math.min(20, 48f / Math.max(1, maxY - minY));
        gap = Math.min(gap, 132f / Math.max(1, maxX - minX));
        float x0 = 785 - (minX + maxX) * gap / 2, y0 = 500 - (minY + maxY) * gap / 2;
        for (DungeonMap.Room room : run.map.rooms) {
            if (!room.visited) continue;
            float x = x0 + room.x * gap, y = y0 + room.y * gap;
            for (Map.Entry<DungeonMap.Dir, DungeonMap.Room> door : room.doors.entrySet()) {
                DungeonMap.Room to = door.getValue();
                s.stroke(x, y, x0 + to.x * gap, y0 + to.y * gap, 2, LINE);
            }
        }
        for (DungeonMap.Room room : run.map.rooms) {
            boolean known = room.visited;
            for (DungeonMap.Room neighbor : room.doors.values()) known |= neighbor.visited;
            if (!known) continue;
            float x = x0 + room.x * gap, y = y0 + room.y * gap;
            Color tint = room == run.room ? PAPER : room.kind == DungeonMap.Kind.BOSS ? RED :
                room.kind == DungeonMap.Kind.SHOP ? MOSS : room.kind == DungeonMap.Kind.TREASURE ? GOLD : LINE;
            s.frame(x - 4, y - 4, 8, 8, tint, room.visited ? tint : INK);
        }
    }

    private void uiText(DungeonRun run, boolean mobile) {
        s.text(s.small, Integer.toString(run.coins), 175, 512, GOLD);
        s.text(s.tiny, run.hero.name, 25, 493, MUTED);
        s.text(s.tiny, run.hp + "/" + run.maxHp, 83, 493, 62, Align.right, PAPER);
        s.text(s.small, "Этаж " + run.floor + " / " + FLOOR_COUNT, 258, 514, GOLD);
        s.text(s.tiny, run.difficulty.label, 368, 513, cached(run.difficulty.color));
        if (run.wave != 0) s.text(s.tiny, "Волна " + run.wave + " / 2", 463, 513, MUTED);
        s.text(s.medium, run.stage().name, 258, 491, PAPER);
        s.label(RunInput.PAUSE_BUTTON, "Пауза", PAPER);
        s.label(RunInput.INVENTORY_BUTTON, "Инвентарь", PAPER);
        if (run.room.kind == DungeonMap.Kind.SHOP) {
            for (int i = 0; i < run.room.offers.size(); i++) {
                DungeonMap.Offer offer = run.room.offers.get(i);
                if (offer.sold) s.centered(s.tiny, "Продано", shopX(i) - 105, shopY(i) + 35, 210, MUTED);
                else {
                    String price = run.owns(offer.item) ? "Уже в инвентаре" : run.price(offer.item) + " монет";
                    itemText(shopX(i), shopY(i), offer.item, price);
                }
            }
        } else if (run.room.kind == DungeonMap.Kind.TREASURE && !run.room.looted) {
            itemText(CX, CY, run.room.reward, "");
        }
        if (run.bannerTime > 0) s.centered(s.small, run.banner, 234, 419, 492, PAPER);
        if (!run.enemies.isEmpty() && run.enemies.get(0).breed.boss()) {
            s.centered(s.tiny, run.stage().bossName, 280, 74, 400, PAPER);
        }
        String prompt = run.prompt();
        if (!prompt.isEmpty()) {
            s.centered(s.small, (mobile ? "" : "E  ·  ") + prompt, 248, 46, 464, PAPER);
        } else if (run.room.kind == DungeonMap.Kind.ENTRY) {
            s.centered(s.small, "Подойди к открытой двери, чтобы начать спуск", 236, 43, 488, MUTED);
        }
        if (mobile) {
            float center = RunInput.ABILITY_BUTTON.y + RunInput.ABILITY_BUTTON.height / 2;
            s.centered(s.small, run.abilityLeft > 0 ? Integer.toString((int) Math.ceil(run.abilityLeft)) + " с" : "Готово",
                RunInput.ABILITY_BUTTON.x, center + 16, RunInput.ABILITY_BUTTON.width, GOLD);
            s.centered(s.small, "Умение", RunInput.ABILITY_BUTTON.x, center - 9, RunInput.ABILITY_BUTTON.width, PAPER);
            if (!prompt.isEmpty()) s.label(RunInput.USE_BUTTON, "Действие", INK);
        }
    }

    private void itemText(float x, float y, DungeonMap.Item item, String price) {
        s.centered(s.small, item.name, x - 105, y + 61, 210, PAPER);
        s.centered(s.tiny, item.description, x - 105, y - 25, 210, MUTED);
        if (!price.isEmpty()) s.centered(s.tiny, price, x - 105, y - 44, 210, GOLD);
    }

    private static int hash(int x) {
        x ^= x >>> 16;
        x *= 0x7feb352d;
        x ^= x >>> 15;
        return x ^ x >>> 16;
    }
}

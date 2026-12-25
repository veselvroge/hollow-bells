package campus.bells;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.physics.box2d.Body;
import com.badlogic.gdx.physics.box2d.BodyDef;
import com.badlogic.gdx.physics.box2d.CircleShape;
import com.badlogic.gdx.physics.box2d.Contact;
import com.badlogic.gdx.physics.box2d.ContactImpulse;
import com.badlogic.gdx.physics.box2d.ContactListener;
import com.badlogic.gdx.physics.box2d.FixtureDef;
import com.badlogic.gdx.physics.box2d.Manifold;
import com.badlogic.gdx.physics.box2d.PolygonShape;
import com.badlogic.gdx.physics.box2d.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import static campus.bells.DungeonMap.Dir;
import static campus.bells.DungeonMap.Item;
import static campus.bells.DungeonMap.Kind;
import static campus.bells.DungeonMap.Offer;
import static campus.bells.DungeonMap.Room;
import static campus.bells.DungeonMap.Weapon;

final class DungeonRun implements AutoCloseable, ContactListener {
    static final float STEP = 1f / 120f;
    static final float LEFT = 100, RIGHT = 860, BOTTOM = 71, TOP = 456;
    static final float CX = (LEFT + RIGHT) / 2, CY = (BOTTOM + TOP) / 2;
    static final float UNIT = 45;
    static final float HERO_RADIUS = 13, DOOR_HALF = 37;
    static final float ENEMY_WAKE_DELAY = .55f, ENTRY_GRACE = .90f;
    static final float ENTRY_SPAWN_CLEARANCE = 165, DOOR_SPAWN_CLEARANCE = 112;
    static final float WAVE_BREAK = 1;
    private static final Floor[] FLOORS = Floor.values();
    static final int FLOOR_COUNT = FLOORS.length;
    static final int FIRE = 1, HIT = 2, HURT = 4, UPGRADE = 8, CLEAR = 16, SPECIAL = 32;
    static final int BOSS_VOLLEY = 64, BOSS_CHARGE = 128, HAZARD_WARNING = 256,
        HAZARD_BLAST = 512, HAZARD_SWEEP = 1024;
    private static final float HAZARD_SIZE_SCALE = 1.28f, HAZARD_WARNING_EXTRA = .14f;
    private static final short PLAYER_FILTER = 1, ENEMY_FILTER = 2, WALL_FILTER = 4;
    private static final short PLAYER_SHOT = 8, ENEMY_SHOT = 16;
    private static final Object PLAYER = new Object();
    private static final Object WALL = new Object();
    private static final int SPAWN_COLUMNS = 7, SPAWN_ROWS = 3;
    private static final int SPAWN_COUNT = SPAWN_COLUMNS * SPAWN_ROWS;
    static final float LANTERN_PULSE_DURATION = .85f, NEEDLE_PULSE_DURATION = 1f,
        FLINT_PULSE_DURATION = .85f, FROST_PULSE_DURATION = 1f, CHOIR_PULSE_DURATION = .9f;
    static final float LANTERN_BURST_RADIUS = 194;
    private static final float LANTERN_BURST_DAMAGE = 68;
    private static final float NEEDLE_IMMUNITY = 1f;
    private static final int FIRST_BOSS_HP = 1170, BOSS_HP_PER_FLOOR = 1500;
    private static final int FINAL_BOSS_BONUS_HP = 2000;
    private static final float SPIRAL_INTERVAL = .19f, SPIRAL_ROTATION = .30f;

    enum Breed { MITE, SENTRY, RAM, WISP, KEEPER, ROOT, FOUNDRY, MIRROR, HEART;
        boolean boss() { return ordinal() >= KEEPER.ordinal(); }
    }

    enum Floor {
        SACRISTY("Затонувшая ризница", "Сторож звона", Breed.KEEPER, "2a2a27", "33332d", "504337"),
        ROOT_CRYPT("Склеп корней", "Корневой хор", Breed.ROOT, "222d2d", "2b3735", "3d5148"),
        FOUNDRY("Литейная бездны", "Пожиратель меди", Breed.FOUNDRY, "32252b", "3b2b32", "5c3d41"),
        GALLERY("Зеркальная галерея", "Зеркальный страж", Breed.MIRROR, "272535", "322d42", "49405e"),
        ABYSS("Колодец безмолвия", "Сердце бездны", Breed.HEART, "202b34", "273743", "3b5261");

        final String name, bossName, ground, tile, wall;
        final Breed boss;

        Floor(String name, String bossName, Breed boss, String ground, String tile, String wall) {
            this.name = name;
            this.bossName = bossName;
            this.boss = boss;
            this.ground = ground;
            this.tile = tile;
            this.wall = wall;
        }
    }

    static final class Controls {
        float moveX, moveY, aimX, aimY;
        boolean fire, special, use;
    }

    static final class Enemy {
        Body body;
        final Breed breed;
        final float maxHp;
        final float radius;
        float hp, timer, hurt, slow, charge;
        final Vector2 direction = new Vector2();
        int pattern;
        int spiralRemaining;
        float spiralAngle, spiralDelay;

        Enemy(Breed breed, float hp, float radius, float delay) {
            this.breed = breed;
            this.hp = maxHp = hp;
            this.radius = radius;
            timer = delay;
        }
    }

    static final class Shot {
        Body body;
        final boolean friendly;
        final boolean freeze;
        final float radius;
        final float damage;
        final String color;
        float remaining;
        int pierce;
        boolean spent;

        Shot(boolean friendly, float radius, float damage, float remaining, boolean freeze, int pierce, String color) {
            this.friendly = friendly;
            this.radius = radius;
            this.damage = damage;
            this.color = color;
            this.remaining = remaining;
            this.freeze = freeze;
            this.pierce = pierce;
        }
    }

    static final class Pillar {
        final Body body;
        final float x, y, half;

        Pillar(Body body, float x, float y, float half) {
            this.body = body;
            this.x = x;
            this.y = y;
            this.half = half;
        }
    }

    static final class Hazard {
        final float x, y, halfWidth, halfHeight;
        final float innerRadius;
        final boolean round;
        final float warning;
        float delay, flash = .24f;

        Hazard(float x, float y, float halfWidth, float halfHeight, boolean round, float delay) {
            this(x, y, halfWidth, halfHeight, round, delay, 0);
        }

        Hazard(float x, float y, float halfWidth, float halfHeight, boolean round, float delay, float innerRadius) {
            this.x = x;
            this.y = y;
            this.halfWidth = halfWidth;
            this.halfHeight = halfHeight;
            this.round = round;
            this.innerRadius = innerRadius;
            this.delay = warning = delay;
        }

        boolean hits(float px, float py) {
            float dx = Math.abs(px - x), dy = Math.abs(py - y);
            if (round) {
                float distanceSquared = dx * dx + dy * dy;
                return distanceSquared <= halfWidth * halfWidth && distanceSquared >= innerRadius * innerRadius;
            }
            return dx <= halfWidth && dy <= halfHeight;
        }
    }

    final Hero hero;
    final Difficulty difficulty;
    final long seed;
    final Body player;
    final List<Enemy> enemies = new ArrayList<>();
    final List<Shot> shots = new ArrayList<>();
    final List<Pillar> pillars = new ArrayList<>();
    final List<Hazard> hazards = new ArrayList<>();
    final List<Item> items = new ArrayList<>();
    private final List<Item> weapons = new ArrayList<>();
    final Vector2 aim = new Vector2(0, 1);
    final Vector2 pulsePoint = new Vector2();
    final Vector2 dashTrailEnd = new Vector2();
    private final Vector2 direction = new Vector2();
    private final Vector2 dash = new Vector2();
    private final World world = new World(new Vector2(), false);

    DungeonMap map;
    Room room;
    int floor, hp, maxHp, coins, killed, roomsCleared, events;
    float time, immunity, abilityLeft, shield, pulse, bannerTime, roomTime;
    int wave;
    float nextWaveAt, wakeAt;
    String banner = "";
    boolean won;
    boolean choirHealed;
    private float damage = 1, moveSpeed = 1, cadence = 1;
    private Item weapon;
    private int extraShot;
    private float fireLeft, dashTime, transitionDelay;
    private Random random;

    DungeonRun(Hero hero, Difficulty difficulty, long seed) {
        this.hero = hero;
        this.difficulty = difficulty;
        this.seed = seed;
        hp = maxHp = hero.health;
        world.setContactListener(this);
        player = circle(CX, CY, HERO_RADIUS, PLAYER_FILTER, ENEMY_FILTER | WALL_FILTER | ENEMY_SHOT,
            false, PLAYER);
        nextFloor();
    }

    static float x(Body body) { return body.getPosition().x * UNIT; }
    static float y(Body body) { return body.getPosition().y * UNIT; }
    Floor stage() { return FLOORS[floor - 1]; }

    void step(Controls input) {
        if (hp == 0 || won) return;
        time += STEP;
        roomTime += STEP;
        transitionDelay = Math.max(0, transitionDelay - STEP);
        immunity = immunity > STEP + .00001f ? immunity - STEP : 0;
        abilityLeft = Math.max(0, abilityLeft - STEP);
        shield = Math.max(0, shield - STEP);
        bannerTime = Math.max(0, bannerTime - STEP);
        pulse = Math.max(0, pulse - STEP);
        fireLeft -= STEP;

        if (input.aimX * input.aimX + input.aimY * input.aimY > .01f) {
            aim.set(input.aimX, input.aimY).nor();
        }
        if (input.special && !enemies.isEmpty() && abilityLeft == 0) {
            special(input);
        }
        if (input.fire && fireLeft <= 0) {
            fireLeft = (weapon == null ? hero.fireDelay : weapon.weapon.cooldown) * cadence;
            attack();
        }
        boolean dashing = dashTime > 0;
        if (dashing) {
            dashTime -= STEP;
            velocity(player, dash.x * 605, dash.y * 605);
        } else {
            direction.set(input.moveX, input.moveY).limit(1).scl(hero.speed * moveSpeed);
            velocity(player, direction.x, direction.y);
        }

        for (Enemy enemy : enemies) {
            if (enemy.hp > 0) updateEnemy(enemy);
        }
        world.step(STEP, 6, 2);
        confine(player, HERO_RADIUS);
        if (dashing) dashTrailEnd.set(x(player), y(player));
        for (Enemy enemy : enemies) confine(enemy.body, enemy.radius);
        collectDefeated();
        collectShots();
        if (!room.cleared && hp > 0) updateEncounter();
        if (!hazards.isEmpty() && hp > 0) updateHazards();
        if (hp > 0 && room.cleared && transitionDelay == 0) {
            if (input.use && interact()) return;
            leaveThroughDoor(input.moveX, input.moveY);
        }
    }

    private void updateEncounter() {
        if (!enemies.isEmpty()) return;
        if (room.kind == Kind.FIGHT && wave == 1) {
            if (nextWaveAt == 0) {
                clearShots();
                nextWaveAt = roomTime + WAVE_BREAK;
                announce("Первая волна отбита");
            } else if (roomTime + .00001f >= nextWaveAt) {
                nextWaveAt = 0;
                wave = 2;
                wakeAt = roomTime + ENEMY_WAKE_DELAY;
                spawnWave();
                announce("Вторая волна");
            }
            return;
        }
        room.cleared = true;
        roomsCleared++;
        coins += room.kind == Kind.BOSS ? 9 + floor : 3 + floor;
        clearShots();
        hazards.clear();
        events |= CLEAR;
        if (room.kind == Kind.BOSS) {
            announce(floor == FLOOR_COUNT ? "Сердце бездны повержено." : "Колокол умолк. Открылся спуск.");
        } else {
            announce("Чисто. Двери открыты.");
        }
    }

    private void nextFloor() {
        floor++;
        if (floor > 1) hp = Math.min(maxHp, hp + 2);
        map = new DungeonMap(seed, floor, weapons);
        enter(map.entry, null);
        announce(stage().name);
    }

    private void enter(Room destination, Dir arrivalFrom) {
        clearShots();
        hazards.clear();
        for (Enemy enemy : enemies) world.destroyBody(enemy.body);
        enemies.clear();
        for (Pillar pillar : pillars) world.destroyBody(pillar.body);
        pillars.clear();
        room = destination;
        room.visited = true;
        roomTime = 0;
        wave = 0;
        nextWaveAt = 0;
        wakeAt = ENEMY_WAKE_DELAY;
        bannerTime = 0;
        pulse = 0;
        transitionDelay = .32f;
        dashTime = 0;
        fireLeft = 0;
        random = new Random(room.seed);
        float px = CX, py = CY;
        if (arrivalFrom != null) {
            px += arrivalFrom.dx * ((RIGHT - LEFT) / 2 - 42);
            py += arrivalFrom.dy * ((TOP - BOTTOM) / 2 - 42);
        }
        player.setTransform(px / UNIT, py / UNIT, 0);
        player.setLinearVelocity(0, 0);
        if (room.kind == Kind.FIGHT) {
            layoutPillars();
            if (!room.cleared) {
                wave = 1;
                spawnWave();
            }
        }
        if (room.kind == Kind.BOSS && !room.cleared) {
            float bx = CX, by = CY + 82;
            if (arrivalFrom != null) {
                bx -= arrivalFrom.dx * 128;
                if (arrivalFrom.dy != 0) by = CY - arrivalFrom.dy * 82;
            }
            spawn(stage().boss, bx, by);
            announce(stage().bossName);
        }
    }

    private void layoutPillars() {
        switch (room.layout) {
            case 0:
                pillar(CX - 123, CY - 52, 18);
                pillar(CX + 123, CY + 52, 18);
                pillar(CX + 48, CY - 98, 18);
                break;
            case 1:
                pillar(CX - 143, CY + 54, 22);
                pillar(CX + 143, CY - 54, 22);
                pillar(CX - 47, CY + 90, 18);
                break;
            case 2:
                pillar(CX, CY + 44, 21);
                pillar(CX, CY - 44, 21);
                pillar(CX - 218, CY + 29, 17);
                pillar(CX + 218, CY - 29, 17);
                break;
            default:
                pillar(CX - 157, CY, 21);
                pillar(CX + 157, CY, 21);
                pillar(CX - 80, CY - 102, 18);
                pillar(CX + 80, CY + 92, 18);
                break;
        }
    }

    private void spawnWave() {
        int count = 2 + floor + random.nextInt(2);
        int offset = random.nextInt(SPAWN_COUNT);
        // The stride is coprime to the grid size, so every spawn slot is visited once.
        for (int i = 0; i < SPAWN_COUNT && enemies.size() < count; i++) {
            int slot = (offset + i * 8) % SPAWN_COUNT;
            float sx = CX + (slot % SPAWN_COLUMNS - SPAWN_COLUMNS / 2) * 86;
            float sy = CY + (slot / SPAWN_COLUMNS - SPAWN_ROWS / 2) * 107;
            if (!safeSpawn(sx, sy)) continue;
            Breed breed = Breed.values()[random.nextInt(floor == 1 ? 3 : 4)];
            spawn(breed, sx, sy);
        }
    }

    private boolean safeSpawn(float sx, float sy) {
        if (Vector2.dst2(sx, sy, x(player), y(player)) < ENTRY_SPAWN_CLEARANCE * ENTRY_SPAWN_CLEARANCE) {
            return false;
        }
        for (Dir door : room.doors.keySet()) {
            float dx = CX + door.dx * (RIGHT - LEFT) / 2;
            float dy = CY + door.dy * (TOP - BOTTOM) / 2;
            if (Vector2.dst2(sx, sy, dx, dy) < DOOR_SPAWN_CLEARANCE * DOOR_SPAWN_CLEARANCE) return false;
        }
        for (Pillar pillar : pillars) {
            float clearance = pillar.half + 24;
            if (Math.abs(sx - pillar.x) < clearance && Math.abs(sy - pillar.y) < clearance) return false;
        }
        return true;
    }

    private void spawn(Breed breed, float sx, float sy) {
        float radius;
        int health;
        switch (breed) {
            case MITE: radius = 13; health = 33; break;
            case RAM: radius = 16; health = 49; break;
            case SENTRY: radius = 14; health = 40; break;
            case WISP: radius = 11; health = 31; break;
            default: radius = 28 + floor * 2; health = FIRST_BOSS_HP + (floor - 1) * BOSS_HP_PER_FLOOR; break;
        }
        if (!breed.boss()) health += (floor - 1) * 11;
        if (breed == Breed.HEART) health += FINAL_BOSS_BONUS_HP;
        Enemy enemy = new Enemy(breed, difficulty.scaleHealth(health), radius, 1.05f + random.nextFloat() * .75f);
        enemy.body = circle(sx, sy, radius, ENEMY_FILTER, PLAYER_FILTER | ENEMY_FILTER | WALL_FILTER | PLAYER_SHOT,
            false, enemy);
        enemies.add(enemy);
    }

    private void updateEnemy(Enemy enemy) {
        enemy.hurt = Math.max(0, enemy.hurt - STEP);
        enemy.slow = Math.max(0, enemy.slow - STEP);
        if (roomTime < wakeAt || enemy.slow > 1) {
            velocity(enemy.body, 0, 0);
            return;
        }
        float ex = x(enemy.body), ey = y(enemy.body);
        direction.set(x(player) - ex, y(player) - ey);
        float distance = direction.len();
        direction.nor();
        if (distance < HERO_RADIUS + enemy.radius + 3) hurtPlayer();
        enemy.timer -= STEP;
        float pace = difficulty.speedMultiplier() * (enemy.slow > 0 ? .50f : 1);
        switch (enemy.breed) {
            case MITE:
                pursue(enemy, direction, (95 + floor * 13) * pace);
                break;
            case SENTRY:
                pursue(enemy, direction, (distance > 204 ? 69 : distance < 110 ? -47 : 0) * pace);
                if (enemy.timer <= 0) {
                    enemy.timer = 1.45f - floor * .09f;
                    shoot(false, ex, ey, direction.angleRad(), 170 + floor * 16, 5, 1, 3.5f, false, 0);
                }
                break;
            case RAM:
                if (enemy.charge > 0) {
                    enemy.charge -= STEP;
                    pursue(enemy, enemy.direction, 278 * pace);
                } else if (enemy.timer < .35f) {
                    pursue(enemy, direction, 0);
                    if (enemy.timer <= 0) {
                        enemy.charge = .43f;
                        enemy.timer = 2.1f;
                        enemy.direction.set(direction);
                    }
                } else {
                    pursue(enemy, direction, 73 * pace);
                }
                break;
            case WISP:
                direction.rotateDeg(32 * MathUtils.sin(time * 3.3f));
                pursue(enemy, direction, 137 * pace);
                if (enemy.timer <= 0) {
                    enemy.timer = 1.9f;
                    shoot(false, ex, ey, direction.angleRad(), 172, 4, 1, 3.5f, false, 0);
                }
                break;
            default:
                updateBoss(enemy, direction, distance, pace);
                break;
        }
    }

    private void updateBoss(Enemy boss, Vector2 toward, float distance, float pace) {
        if (boss.spiralRemaining > 0) {
            velocity(boss.body, 0, 0);
            boss.spiralDelay -= STEP;
            if (boss.spiralDelay <= 0) fireSpiral(boss);
            return;
        }
        if (boss.charge > 0) {
            boss.charge -= STEP;
            pursue(boss, boss.direction, 314 * pace);
            return;
        }
        if (boss.timer < .36f) {
            velocity(boss.body, 0, 0);
        } else if (boss.breed == Breed.ROOT || boss.breed == Breed.MIRROR) {
            float speed = distance < 170 ? -75 : distance > 250 ? 63 : 33;
            pursue(boss, toward.rotateDeg(28), speed * pace);
            toward.rotateDeg(-28);
        } else {
            pursue(boss, toward, (boss.breed == Breed.FOUNDRY || boss.breed == Breed.HEART ? 101 : 71) * pace);
        }
        if (boss.timer > 0) return;
        float ex = x(boss.body), ey = y(boss.body), angle = toward.angleRad();
        boolean raging = boss.hp < boss.maxHp / 2;
        int variants = floor + (boss.breed == Breed.HEART ? 3 : 2);
        int pattern = boss.pattern++ % variants;
        boss.timer = raging ? 1.15f : 1.62f;
        int previousShots = shots.size(), previousHazards = hazards.size();
        float px = x(player), py = y(player);
        switch (boss.breed) {
            case KEEPER:
                switch (pattern) {
                    case 0: ring(ex, ey, angle, raging ? 12 : 9, 154); break;
                    case 1: chargeBoss(boss, toward); break;
                    default:
                        ring(ex, ey, angle, 8, 118);
                        ring(ex, ey, angle + .39f, 8, 214);
                        break;
                }
                break;
            case ROOT:
                switch (pattern) {
                    case 0: ring(ex, ey, angle + .2f, raging ? 12 : 8, 166); break;
                    case 1: fan(false, ex, ey, angle, raging ? 7 : 5, .28f, 229, 6, 1, 3, false, 0); break;
                    case 2:
                        ring(ex, ey, angle, 7, 123);
                        ring(ex, ey, angle + .45f, 7, 198);
                        break;
                    default:
                        bomb(px, py, 49, .69f);
                        bomb(px - 95, py + 30, 43, .86f);
                        bomb(px + 95, py - 30, 43, 1.01f);
                        break;
                }
                break;
            case FOUNDRY:
                switch (pattern) {
                    case 0:
                        ring(ex, ey, boss.pattern * .28f, raging ? 16 : 12, 183);
                        fan(false, ex, ey, angle, raging ? 5 : 3, .19f, 247, 5, 1, 3, false, 0);
                        break;
                    case 1:
                        lane(true, px, 25, .65f);
                        lane(true, px - 124, 19, .82f);
                        lane(true, px + 124, 19, .98f);
                        break;
                    case 2:
                        bomb(px, py, 62, .68f);
                        bomb(px + (px < CX ? 110 : -110), py, 49, .96f);
                        bomb(px, py + (py < CY ? 92 : -92), 47, 1.12f);
                        break;
                    case 3:
                        fan(false, ex, ey, angle, raging ? 11 : 9, .16f, 272, 7, 1, 3, false, 0);
                        break;
                    default:
                        lane(false, py, 23, .76f);
                        lane(true, px, 23, .91f);
                        ring(ex, ey, angle, 8, 138);
                        break;
                }
                break;
            case MIRROR:
                switch (pattern) {
                    case 0:
                        fan(false, ex, ey, angle - .49f, 4, .16f, 206, 6, 1, 3, false, 0);
                        fan(false, ex, ey, angle + .49f, 4, .16f, 206, 6, 1, 3, false, 0);
                        break;
                    case 1:
                        lane(true, px, 24, .69f);
                        lane(true, 2 * CX - px, 24, .94f);
                        break;
                    case 2:
                        ring(ex, ey, angle, raging ? 14 : 11, 155);
                        bomb(2 * CX - px, 2 * CY - py, 53, .88f);
                        break;
                    case 3: chargeBoss(boss, toward); break;
                    case 4:
                        bomb(px, py, 56, .71f);
                        bomb(2 * CX - px, py, 48, .91f);
                        bomb(px, 2 * CY - py, 48, 1.09f);
                        break;
                    default:
                        lane(false, 2 * CY - py, 23, .76f);
                        bomb(px, py, 50, .94f);
                        break;
                }
                break;
            case HEART:
                switch (pattern) {
                    case 0:
                        ring(ex, ey, angle, 12, 118);
                        ring(ex, ey, angle + .26f, 12, 222);
                        break;
                    case 1:
                        lane(false, py, 26, .67f);
                        lane(true, px, 26, .91f);
                        lane(false, py + (py < CY ? 110 : -110), 23, 1.09f);
                        break;
                    case 2:
                        bomb(ex, ey, 70, .83f);
                        bomb(px, py, 54, 1.07f);
                        break;
                    case 3:
                        fan(false, ex, ey, angle, raging ? 11 : 9, .18f, 256, 6, 1, 3, false, 0);
                        chargeBoss(boss, toward);
                        break;
                    case 4:
                        bomb(px, py, 61, .85f);
                        ring(ex, ey, angle + .31f, 10, 168);
                        break;
                    case 5:
                        circleHazard(CX, CY, 135, 55, .98f);
                        break;
                    case 6:
                        for (int i = 0; i < 4; i++) {
                            float center = CX + (i - 1.5f) * 140 * (px < CX ? 1 : -1);
                            lane(true, center, 23, .68f + i * .21f);
                        }
                        break;
                    default:
                        boss.spiralRemaining = raging ? 7 : 6;
                        boss.spiralAngle = angle;
                        boss.spiralDelay = 0;
                        boss.timer = (boss.spiralRemaining - 1) * SPIRAL_INTERVAL + .6f;
                        fireSpiral(boss);
                        break;
                }
                break;
            default:
                break;
        }
        if (shots.size() > previousShots) events |= BOSS_VOLLEY;
        if (hazards.size() > previousHazards) {
            events |= HAZARD_WARNING;
            boss.timer = Math.max(boss.timer, hazards.get(hazards.size() - 1).delay + .14f);
        }
    }

    private void chargeBoss(Enemy boss, Vector2 toward) {
        boss.direction.set(toward);
        boss.charge = .52f;
        events |= BOSS_CHARGE;
    }

    private void fireSpiral(Enemy boss) {
        ring(x(boss.body), y(boss.body), boss.spiralAngle, 4, 196);
        boss.spiralRemaining--;
        boss.spiralAngle += SPIRAL_ROTATION;
        boss.spiralDelay += SPIRAL_INTERVAL;
        events |= BOSS_VOLLEY;
    }

    private void bomb(float x, float y, float radius, float delay) {
        circleHazard(x, y, radius, 0, delay);
    }

    private void circleHazard(float x, float y, float radius, float innerRadius, float delay) {
        radius *= HAZARD_SIZE_SCALE;
        hazards.add(new Hazard(MathUtils.clamp(x, LEFT + radius, RIGHT - radius),
            MathUtils.clamp(y, BOTTOM + radius, TOP - radius), radius, radius, true,
            delay + HAZARD_WARNING_EXTRA, innerRadius * HAZARD_SIZE_SCALE));
    }

    private void lane(boolean vertical, float center, float width, float delay) {
        width *= HAZARD_SIZE_SCALE;
        float x = vertical ? MathUtils.clamp(center, LEFT + width, RIGHT - width) : CX;
        float y = vertical ? CY : MathUtils.clamp(center, BOTTOM + width, TOP - width);
        hazards.add(new Hazard(x, y, vertical ? width : (RIGHT - LEFT) / 2,
            vertical ? (TOP - BOTTOM) / 2 : width, false, delay + HAZARD_WARNING_EXTRA));
    }

    private void updateHazards() {
        float px = x(player), py = y(player);
        for (Iterator<Hazard> it = hazards.iterator(); it.hasNext();) {
            Hazard hazard = it.next();
            if (hazard.delay > 0) {
                hazard.delay -= STEP;
                if (hazard.delay <= 0) {
                    events |= hazard.round ? HAZARD_BLAST : HAZARD_SWEEP;
                    if (hazard.hits(px, py)) hurtPlayer();
                }
            } else {
                hazard.flash -= STEP;
                if (hazard.flash <= 0) it.remove();
            }
        }
    }

    private void attack() {
        float px = x(player) + aim.x * 20, py = y(player) + aim.y * 20;
        float angle = aim.angleRad(), power = hero.damage * damage;
        if (weapon != null) {
            Weapon stats = weapon.weapon;
            fan(true, px, py, angle, stats.count + extraShot, stats.spread, stats.speed,
                stats.radius, stats.damage * damage, stats.life, stats.freeze, stats.pierce);
            events |= FIRE;
            return;
        }
        switch (hero) {
            case NEEDLE:
                fan(true, px, py, angle, 1 + extraShot, .16f, 560, 3, power, 1.1f, false, 2);
                break;
            case FLINT:
                fan(true, px, py, angle, 5 + extraShot, .16f, 462, 4, power, .45f, false, 0);
                break;
            case FROST:
                fan(true, px, py, angle, 1 + extraShot, .20f, 370, 8, power, 1.35f, true, 0);
                break;
            case CHOIR:
                fan(true, px, py, angle, 2 + extraShot, .11f, 440, 5, power, 1.15f, false, 0);
                break;
            default:
                fan(true, px, py, angle, 1 + extraShot, .16f, 462, 6, power, 1.2f, false, 0);
                break;
        }
        events |= FIRE;
    }

    private void special(Controls input) {
        abilityLeft = hero.cooldown;
        float px = x(player), py = y(player);
        pulsePoint.set(px, py);
        events |= SPECIAL;
        switch (hero) {
            case LANTERN:
                pulse = LANTERN_PULSE_DURATION;
                for (Enemy enemy : enemies) {
                    if (Vector2.dst2(px, py, x(enemy.body), y(enemy.body)) < LANTERN_BURST_RADIUS * LANTERN_BURST_RADIUS) {
                        injure(enemy, LANTERN_BURST_DAMAGE * damage, false);
                    }
                }
                for (Shot shot : shots) {
                    if (!shot.friendly && Vector2.dst2(px, py, x(shot.body), y(shot.body)) < LANTERN_BURST_RADIUS * LANTERN_BURST_RADIUS) {
                        shot.spent = true;
                    }
                }
                break;
            case NEEDLE:
                pulse = NEEDLE_PULSE_DURATION;
                dashTrailEnd.set(px, py);
                dash.set(input.moveX, input.moveY);
                if (dash.len2() < .05f) dash.set(aim);
                dash.nor();
                dashTime = .22f;
                immunity = Math.max(immunity, NEEDLE_IMMUNITY);
                break;
            case FLINT:
                pulse = FLINT_PULSE_DURATION;
                shield = 4;
                break;
            case FROST:
                pulse = FROST_PULSE_DURATION;
                for (Enemy enemy : enemies) enemy.slow = 3;
                break;
            case CHOIR:
                pulse = CHOIR_PULSE_DURATION;
                choirHealed = hp < maxHp;
                hp = Math.min(maxHp, hp + 1);
                for (int i = 0; i < 12; i++) {
                    shoot(true, px, py, i * MathUtils.PI2 / 12, 390, 7, 29 * damage, 1.1f, false, 1);
                }
                break;
        }
    }

    private void ring(float sx, float sy, float angle, int count, float speed) {
        for (int i = 0; i < count; i++) {
            shoot(false, sx, sy, angle + i * MathUtils.PI2 / count, speed, 6, 1, 4, false, 0);
        }
    }

    private void fan(boolean friendly, float sx, float sy, float angle, int count, float spread,
                     float speed, float radius, float power, float life, boolean freeze, int piercing) {
        for (int i = 0; i < count; i++) {
            shoot(friendly, sx, sy, angle + (i - (count - 1) / 2f) * spread, speed, radius,
                power, life, freeze, piercing);
        }
    }

    private void shoot(boolean friendly, float sx, float sy, float angle, float speed, float radius,
                       float power, float life, boolean freeze, int piercing) {
        String color = friendly ? (weapon == null ? hero.color : weapon.color) : null;
        Shot shot = new Shot(friendly, radius, power, life, freeze, piercing, color);
        shot.body = circle(sx, sy, radius, friendly ? PLAYER_SHOT : ENEMY_SHOT,
            WALL_FILTER | (friendly ? ENEMY_FILTER : PLAYER_FILTER), true, shot);
        velocity(shot.body, MathUtils.cos(angle) * speed, MathUtils.sin(angle) * speed);
        shots.add(shot);
    }

    private void hurtPlayer() {
        if (hp > 0 && immunity == 0 && shield == 0 && roomTime >= ENTRY_GRACE) {
            hp--;
            immunity = 1.05f;
            events |= HURT;
        }
    }

    private void injure(Enemy enemy, float power, boolean freeze) {
        if (enemy.hp <= 0) return;
        enemy.hp -= power;
        enemy.hurt = .12f;
        if (freeze) enemy.slow = Math.max(enemy.slow, .85f);
        events |= HIT;
    }

    private void collectDefeated() {
        for (Iterator<Enemy> it = enemies.iterator(); it.hasNext();) {
            Enemy enemy = it.next();
            if (enemy.hp <= 0) {
                world.destroyBody(enemy.body);
                it.remove();
                killed++;
                coins += enemy.breed.boss() ? 4 : 1;
            }
        }
    }

    private void collectShots() {
        for (Iterator<Shot> it = shots.iterator(); it.hasNext();) {
            Shot shot = it.next();
            shot.remaining -= STEP;
            float px = x(shot.body), py = y(shot.body);
            if (shot.spent || shot.remaining <= 0 || px < LEFT || px > RIGHT || py < BOTTOM || py > TOP) {
                world.destroyBody(shot.body);
                it.remove();
            }
        }
    }

    private void clearShots() {
        for (Shot shot : shots) world.destroyBody(shot.body);
        shots.clear();
    }

    private void leaveThroughDoor(float mx, float my) {
        float px = x(player), py = y(player);
        for (Dir door : room.doors.keySet()) {
            boolean horizontal = door.dx != 0;
            float alignment = horizontal ? Math.abs(py - CY) : Math.abs(px - CX);
            float distance = horizontal ? (RIGHT - LEFT) / 2 - (px - CX) * door.dx
                : (TOP - BOTTOM) / 2 - (py - CY) * door.dy;
            if (alignment < DOOR_HALF && distance <= HERO_RADIUS + 3 && mx * door.dx + my * door.dy > .25f) {
                enter(room.doors.get(door), door.opposite());
                return;
            }
        }
    }

    static float shopX(int slot) { return CX + (slot < 3 ? (slot - 1) * 230 : (slot == 3 ? -155 : 155)); }
    static float shopY(int slot) { return CY + (slot < 3 ? 68 : -68); }

    int price(Item item) {
        if (item == Item.POTION) return 5 + floor;
        return (item.weapon() ? item.weapon.price : 8) + floor * 2;
    }

    Item weapon() { return weapon; }
    int weaponCount() { return weapons.size(); }
    Item ownedWeapon(int index) { return weapons.get(index); }
    boolean owns(Item item) { return weapons.contains(item); }

    boolean equip(Item item) {
        if (item == weapon || (item != null && !weapons.contains(item))) return false;
        weapon = item;
        return true;
    }

    private Offer nearbyOffer() {
        for (int i = 0; i < room.offers.size(); i++) {
            Offer offer = room.offers.get(i);
            if (!offer.sold && near(shopX(i), shopY(i))) return offer;
        }
        return null;
    }

    String prompt() {
        if (room.kind == Kind.TREASURE && !room.looted && near(CX, CY)) {
            return "Взять «" + room.reward.name + "»";
        }
        if (room.kind == Kind.SHOP) {
            Offer offer = nearbyOffer();
            if (offer != null && !owns(offer.item)) {
                return "Купить «" + offer.item.name + "» за " + price(offer.item);
            }
        }
        if (room.kind == Kind.BOSS && room.cleared && near(CX, CY)) {
            return floor == FLOOR_COUNT ? "Погасить последний колокол" : "Спуститься на следующий этаж";
        }
        return "";
    }

    private boolean interact() {
        if (room.kind == Kind.TREASURE && !room.looted && near(CX, CY)) {
            room.looted = true;
            upgrade(room.reward);
        } else if (room.kind == Kind.SHOP) {
            Offer offer = nearbyOffer();
            if (offer != null) buy(offer);
        } else if (room.kind == Kind.BOSS && near(CX, CY)) {
            if (floor == FLOOR_COUNT) won = true;
            else nextFloor();
            return true;
        }
        return false;
    }

    private void buy(Offer offer) {
        Item item = offer.item;
        if (owns(item)) {
            announce("Это оружие уже в инвентаре");
            return;
        }
        int price = price(item);
        if (coins < price) {
            announce("Не хватает монет");
            return;
        }
        if (item == Item.POTION && hp == maxHp) {
            announce("Здоровье уже полное");
            return;
        }
        coins -= price;
        offer.sold = true;
        upgrade(item);
    }

    private void upgrade(Item item) {
        if (item.weapon()) {
            weapons.add(item);
            equip(item);
        } else if (item == Item.POTION) {
            hp = Math.min(maxHp, hp + 3);
        } else {
            switch (item) {
                case EMBER: damage *= 1.25f; break;
                case SILVER: cadence = Math.max(.54f, cadence / 1.20f); break;
                case HEART: maxHp += 2; hp += 2; break;
                case FEATHER: moveSpeed *= 1.18f; break;
                case FORK: extraShot++; break;
            }
            items.add(item);
        }
        events |= UPGRADE;
        announce(item.name + "   ·   " + item.description);
    }

    private boolean near(float px, float py) {
        return Vector2.dst2(px, py, x(player), y(player)) <= 55 * 55;
    }

    private void announce(String text) {
        banner = text;
        bannerTime = 2.35f;
    }

    private Body circle(float px, float py, float radius, short category, int mask, boolean sensor, Object tag) {
        BodyDef definition = new BodyDef();
        definition.type = BodyDef.BodyType.DynamicBody;
        definition.position.set(px / UNIT, py / UNIT);
        definition.fixedRotation = true;
        definition.allowSleep = false;
        Body body = world.createBody(definition);
        CircleShape shape = new CircleShape();
        shape.setRadius(radius / UNIT);
        FixtureDef fixture = new FixtureDef();
        fixture.shape = shape;
        fixture.density = 1;
        fixture.friction = 0;
        fixture.isSensor = sensor;
        fixture.filter.categoryBits = category;
        fixture.filter.maskBits = (short) mask;
        body.createFixture(fixture);
        body.setUserData(tag);
        shape.dispose();
        return body;
    }

    private void pillar(float px, float py, float half) {
        BodyDef definition = new BodyDef();
        definition.position.set(px / UNIT, py / UNIT);
        Body body = world.createBody(definition);
        PolygonShape shape = new PolygonShape();
        shape.setAsBox(half / UNIT, half / UNIT);
        FixtureDef fixture = new FixtureDef();
        fixture.shape = shape;
        fixture.filter.categoryBits = WALL_FILTER;
        fixture.filter.maskBits = PLAYER_FILTER | ENEMY_FILTER | ENEMY_SHOT | PLAYER_SHOT;
        body.createFixture(fixture);
        body.setUserData(WALL);
        shape.dispose();
        pillars.add(new Pillar(body, px, py, half));
    }

    private static void confine(Body body, float radius) {
        float px = x(body), py = y(body);
        float nx = MathUtils.clamp(px, LEFT + radius, RIGHT - radius);
        float ny = MathUtils.clamp(py, BOTTOM + radius, TOP - radius);
        if (nx != px || ny != py) body.setTransform(nx / UNIT, ny / UNIT, 0);
    }

    private static void pursue(Enemy enemy, Vector2 toward, float speed) {
        velocity(enemy.body, toward.x * speed, toward.y * speed);
    }

    private static void velocity(Body body, float vx, float vy) {
        body.setLinearVelocity(vx / UNIT, vy / UNIT);
    }

    @Override public void beginContact(Contact contact) {
        Object a = contact.getFixtureA().getBody().getUserData();
        Object b = contact.getFixtureB().getBody().getUserData();
        if (a instanceof Shot) contact((Shot) a, b);
        if (b instanceof Shot) contact((Shot) b, a);
    }

    private void contact(Shot shot, Object target) {
        if (shot.spent) return;
        if (target == WALL) {
            shot.spent = true;
        } else if (target == PLAYER && !shot.friendly) {
            hurtPlayer();
            shot.spent = true;
        } else if (target instanceof Enemy && shot.friendly) {
            Enemy enemy = (Enemy) target;
            if (enemy.hp > 0) {
                injure(enemy, shot.damage, shot.freeze);
                shot.spent = shot.pierce-- <= 0;
            }
        }
    }

    @Override public void endContact(Contact contact) { }
    @Override public void preSolve(Contact contact, Manifold previous) { }
    @Override public void postSolve(Contact contact, ContactImpulse impulse) { }
    @Override public void close() { world.dispose(); }
}

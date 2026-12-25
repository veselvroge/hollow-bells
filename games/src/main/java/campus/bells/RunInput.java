package campus.bells;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;

final class RunInput {
    enum Menu { NONE, PAUSE, INVENTORY }

    static final Rectangle PAUSE_BUTTON = new Rectangle(869, 485, 70, 38);
    static final Rectangle INVENTORY_BUTTON = new Rectangle(573, 485, 134, 38);
    static final Rectangle ABILITY_BUTTON = new Rectangle(854, 266, 92, 66);
    static final Rectangle USE_BUTTON = new Rectangle(869, 352, 77, 52);
    static final float STICK_RADIUS = 45, STICK_INNER_RADIUS = 35;
    private static final float STICK_TRAVEL = STICK_RADIUS - 1;
    private static final int POINTERS = 10;

    final DungeonRun.Controls frame = new DungeonRun.Controls();
    final Vector2 moveBase = new Vector2(57, 141);
    final Vector2 aimBase = new Vector2(904, 141);
    final Vector2 moveHandle = new Vector2(moveBase);
    final Vector2 aimHandle = new Vector2(aimBase);
    private final Vector2 position = new Vector2();
    private final Vector2 target = new Vector2();
    private final boolean[] down = new boolean[POINTERS];
    private final Viewport viewport;
    private final boolean mobile;
    private int movePointer = -1, aimPointer = -1;

    RunInput(Viewport viewport, boolean mobile) {
        this.viewport = viewport;
        this.mobile = mobile;
    }

    Vector2 pointer(int index) {
        return viewport.unproject(position.set(Gdx.input.getX(index), Gdx.input.getY(index)));
    }

    Menu read(DungeonRun run) {
        boolean pause = key(Input.Keys.P) || key(Input.Keys.ESCAPE) || key(Input.Keys.BACK);
        frame.special |= key(Input.Keys.SHIFT_LEFT) || key(Input.Keys.SHIFT_RIGHT) || key(Input.Keys.Q);
        frame.use |= key(Input.Keys.E);
        if (pause) return Menu.PAUSE;
        if (key(Input.Keys.I)) return Menu.INVENTORY;
        if (mobile) return touch(run);
        if (Gdx.input.justTouched()) {
            Menu pressed = menuAt(pointer(0));
            if (pressed != Menu.NONE) return pressed;
        }
        keyboard(run);
        return Menu.NONE;
    }

    private void keyboard(DungeonRun run) {
        frame.moveX = axis(Input.Keys.A, Input.Keys.D);
        frame.moveY = axis(Input.Keys.S, Input.Keys.W);
        frame.aimX = axis(Input.Keys.LEFT, Input.Keys.RIGHT);
        frame.aimY = axis(Input.Keys.DOWN, Input.Keys.UP);
        frame.fire = frame.aimX != 0 || frame.aimY != 0;
        if (Gdx.input.isButtonPressed(Input.Buttons.LEFT) && menuAt(pointer(0)) == Menu.NONE) {
            frame.aimX = position.x - DungeonRun.x(run.player);
            frame.aimY = position.y - DungeonRun.y(run.player);
            frame.fire = true;
        } else if (Gdx.input.isKeyPressed(Input.Keys.SPACE)) {
            aimAtClosest(run);
            frame.fire = true;
        }
    }

    private Menu touch(DungeonRun run) {
        Menu menu = Menu.NONE;
        for (int i = 0; i < POINTERS; i++) {
            boolean touched = Gdx.input.isTouched(i);
            if (!touched) {
                if (movePointer == i) movePointer = -1;
                if (aimPointer == i) aimPointer = -1;
            } else if (!down[i]) {
                Vector2 point = pointer(i);
                Menu pressed = menuAt(point);
                if (pressed != Menu.NONE) menu = pressed;
                else if (ABILITY_BUTTON.contains(point)) frame.special = true;
                else if (USE_BUTTON.contains(point) && !run.prompt().isEmpty()) frame.use = true;
                else if (point.y > 44 && point.y < 464 && point.x >= 0 && point.x <= Scene.WIDTH) {
                    if (point.x < Scene.WIDTH / 2 && movePointer < 0) {
                        movePointer = i;
                        moveBase.set(point);
                    } else if (point.x >= Scene.WIDTH / 2 && aimPointer < 0) {
                        aimPointer = i;
                        aimBase.set(point);
                    }
                }
            }
            down[i] = touched;
        }
        frame.moveX = frame.moveY = frame.aimX = frame.aimY = 0;
        frame.fire = aimPointer >= 0;
        if (movePointer >= 0) {
            target.set(pointer(movePointer)).sub(moveBase).limit(STICK_TRAVEL);
            moveHandle.set(moveBase).add(target);
            if (target.len2() > 25) {
                frame.moveX = target.x / STICK_INNER_RADIUS;
                frame.moveY = target.y / STICK_INNER_RADIUS;
            }
        } else {
            moveHandle.set(moveBase.set(57, 141));
        }
        if (aimPointer >= 0) {
            target.set(pointer(aimPointer)).sub(aimBase).limit(STICK_TRAVEL);
            aimHandle.set(aimBase).add(target);
            if (target.len2() > 64) {
                frame.aimX = target.x;
                frame.aimY = target.y;
            } else {
                aimAtClosest(run);
            }
        } else {
            aimHandle.set(aimBase.set(904, 141));
        }
        return menu;
    }

    private static Menu menuAt(Vector2 point) {
        if (PAUSE_BUTTON.contains(point)) return Menu.PAUSE;
        if (INVENTORY_BUTTON.contains(point)) return Menu.INVENTORY;
        return Menu.NONE;
    }

    private void aimAtClosest(DungeonRun run) {
        float px = DungeonRun.x(run.player), py = DungeonRun.y(run.player);
        float nearest = Float.POSITIVE_INFINITY;
        for (DungeonRun.Enemy enemy : run.enemies) {
            float dx = DungeonRun.x(enemy.body) - px, dy = DungeonRun.y(enemy.body) - py;
            float distance = dx * dx + dy * dy;
            if (distance < nearest) {
                nearest = distance;
                frame.aimX = dx;
                frame.aimY = dy;
            }
        }
    }

    void reset() {
        movePointer = aimPointer = -1;
        frame.special = frame.use = false;
        for (int i = 0; i < POINTERS; i++) down[i] = Gdx.input.isTouched(i);
    }

    static boolean key(int key) { return Gdx.input.isKeyJustPressed(key); }

    private static int axis(int negative, int positive) {
        return (Gdx.input.isKeyPressed(positive) ? 1 : 0) - (Gdx.input.isKeyPressed(negative) ? 1 : 0);
    }
}

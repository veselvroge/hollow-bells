package campus.bells;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.physics.box2d.Box2D;

import java.util.EnumMap;
import java.util.Map;

import static campus.bells.DungeonMap.Item;
import static campus.bells.DungeonRun.FLOOR_COUNT;
import static campus.bells.RunInput.key;
import static campus.bells.Scene.*;

public final class HollowBells extends ApplicationAdapter {
    private enum Screen { TITLE, DIFFICULTY, SELECT, HELP, RUN, INVENTORY, PAUSE, DEAD, WON }
    private enum BossCue {
        VOLLEY(DungeonRun.BOSS_VOLLEY, "boss-volley", .63f),
        CHARGE(DungeonRun.BOSS_CHARGE, "boss-charge", .73f),
        WARNING(DungeonRun.HAZARD_WARNING, "boss-warning", .77f),
        BLAST(DungeonRun.HAZARD_BLAST, "boss-blast", .96f),
        SWEEP(DungeonRun.HAZARD_SWEEP, "boss-sweep", .90f);

        final int event;
        final String asset;
        final float volume;

        BossCue(int event, String asset, float volume) {
            this.event = event;
            this.asset = asset;
            this.volume = volume;
        }
    }

    private static final Rectangle PLAY = new Rectangle(70, 155, 254, 53);
    private static final Rectangle HELP = new Rectangle(70, 93, 254, 46);
    private static final Rectangle SOUND = new Rectangle(786, 477, 136, 37);
    private static final Rectangle BACK = new Rectangle(39, 25, 122, 38);
    private static final Rectangle CHOOSE_HERO = new Rectangle(665, 49, 255, 54);
    private static final Rectangle DESCEND = new Rectangle(693, 104, 221, 52);
    private static final Rectangle PRIMARY = new Rectangle(331, 171, 298, 46);
    private static final Rectangle SECONDARY = new Rectangle(331, 112, 298, 42);
    private static final Rectangle MUTE = new Rectangle(331, 59, 298, 37);
    private static final Rectangle CLOSE_INVENTORY = new Rectangle(716, 44, 161, 39);
    private static final Color OVERLAY = color("111516e8"), CARD = color("292c2c"), DUSK = color("191b1d");
    private static final Color CLEAR = new Color(0, 0, 0, 0);
    private static final Hero[] HEROES = Hero.values();
    private static final Difficulty[] LEVELS = Difficulty.values();
    private static final Rectangle[] CARDS = new Rectangle[HEROES.length];
    private static final Rectangle[] LEVEL_CARDS = new Rectangle[LEVELS.length];

    static {
        for (int i = 0; i < CARDS.length; i++) CARDS[i] = new Rectangle(38 + i * 178, 225, 168, 188);
        for (int i = 0; i < LEVEL_CARDS.length; i++) LEVEL_CARDS[i] = new Rectangle(39 + i * 300, 137, 281, 257);
    }

    private Scene s;
    private RunArt art;
    private RunInput input;
    private Preferences records;
    private DungeonRun run;
    private final EnumMap<Item, Integer> relics = new EnumMap<>(Item.class);
    private final EnumMap<BossCue, Sound> bossSounds = new EnumMap<>(BossCue.class);
    private final Rectangle weaponRow = new Rectangle(83, 0, 398, 41);
    private Sound fire, strike, hurt, chime;
    private Music music;
    private Screen screen = Screen.TITLE;
    private boolean mobile, audio;
    private int chosen;
    private int level;
    private float accumulator, menuTime, fireAudioDelay, hitAudioDelay;

    @Override public void create() {
        Box2D.init();
        s = new Scene();
        art = new RunArt(s);
        mobile = Gdx.app.getType() == Application.ApplicationType.Android || Gdx.app.getType() == Application.ApplicationType.iOS;
        input = new RunInput(s.viewport, mobile);
        Gdx.input.setCatchKey(Input.Keys.BACK, true);
        records = Gdx.app.getPreferences("hollow-bells");
        audio = records.getBoolean("audio", true);
        chosen = Math.max(0, Math.min(HEROES.length - 1, records.getInteger("hero", 0)));
        level = Math.max(0, Math.min(LEVELS.length - 1, records.getInteger("difficulty", Difficulty.NORMAL.ordinal())));
        fire = sound("fire");
        strike = sound("strike");
        hurt = sound("hurt");
        chime = sound("chime");
        for (BossCue cue : BossCue.values()) bossSounds.put(cue, sound(cue.asset));
        music = Gdx.audio.newMusic(Gdx.files.internal("sound/combat-loop.wav"));
        music.setLooping(true);
        updateMusic();
    }

    private Sound sound(String name) { return Gdx.audio.newSound(Gdx.files.internal("sound/" + name + ".wav")); }

    @Override public void resize(int width, int height) { s.viewport.update(width, height, true); }

    @Override public void render() {
        float delta = Math.min(.075f, Gdx.graphics.getDeltaTime());
        menuTime += delta;
        switch (screen) {
            case TITLE: titleInput(); break;
            case DIFFICULTY: difficultyInput(); break;
            case SELECT: selectInput(); break;
            case HELP: if (tap(BACK) || back()) screen = Screen.TITLE; break;
            case RUN: runFrame(delta); break;
            case INVENTORY: inventoryInput(); break;
            case PAUSE: pauseInput(); break;
            case DEAD: case WON: resultInput(); break;
        }
        s.begin();
        switch (screen) {
            case TITLE: title(); break;
            case DIFFICULTY: difficulty(); break;
            case SELECT: select(); break;
            case HELP: help(); break;
            default:
                art.draw(run, input, mobile);
                if (screen == Screen.INVENTORY) drawInventory();
                else if (screen != Screen.RUN) overlay();
                break;
        }
    }

    private void titleInput() {
        if (tap(PLAY) || key(Input.Keys.ENTER) || key(Input.Keys.SPACE)) screen = Screen.DIFFICULTY;
        else if (mobile && tap(HELP)) screen = Screen.HELP;
        else if (tap(SOUND) || key(Input.Keys.M)) toggleAudio();
        else if (key(Input.Keys.BACK)) Gdx.app.exit();
    }

    private void difficultyInput() {
        if (key(Input.Keys.LEFT)) level = Math.floorMod(level - 1, LEVELS.length);
        if (key(Input.Keys.RIGHT)) level = (level + 1) % LEVELS.length;
        for (int i = 0; i < LEVEL_CARDS.length; i++) {
            if (tap(LEVEL_CARDS[i]) || key(Input.Keys.NUM_1 + i)) level = i;
        }
        if (tap(CHOOSE_HERO) || key(Input.Keys.ENTER) || key(Input.Keys.SPACE)) screen = Screen.SELECT;
        else if (tap(BACK) || back()) screen = Screen.TITLE;
    }

    private void selectInput() {
        if (key(Input.Keys.LEFT)) chosen = Math.floorMod(chosen - 1, HEROES.length);
        if (key(Input.Keys.RIGHT)) chosen = (chosen + 1) % HEROES.length;
        for (int i = 0; i < CARDS.length; i++) if (tap(CARDS[i])) chosen = i;
        if (tap(DESCEND) || key(Input.Keys.ENTER) || key(Input.Keys.SPACE)) startRun();
        else if (tap(BACK) || back()) screen = Screen.DIFFICULTY;
    }

    private void startRun() {
        closeRun();
        run = new DungeonRun(HEROES[chosen], LEVELS[level], System.nanoTime());
        records.putInteger("hero", chosen).putInteger("difficulty", level).flush();
        accumulator = 0;
        input.reset();
        screen = Screen.RUN;
        updateMusic();
    }

    private void runFrame(float delta) {
        RunInput.Menu menu = input.read(run);
        if (menu != RunInput.Menu.NONE) {
            if (menu == RunInput.Menu.PAUSE) pauseRun();
            else openInventory();
            return;
        }
        accumulator += delta;
        while (accumulator >= DungeonRun.STEP) {
            accumulator -= DungeonRun.STEP;
            run.step(input.frame);
            input.frame.special = input.frame.use = false;
        }
        soundEvents(delta);
        if (run.hp == 0 || run.won) {
            screen = run.won ? Screen.WON : Screen.DEAD;
            int best = records.getInteger("best", 0);
            records.putInteger("best", Math.max(best, run.roomsCleared));
            if (run.won) records.putInteger("wins", records.getInteger("wins", 0) + 1);
            records.flush();
            updateMusic();
        }
    }

    private void openInventory() {
        relics.clear();
        for (Item item : run.items) relics.merge(item, 1, Integer::sum);
        screen = Screen.INVENTORY;
        updateMusic();
    }

    private void inventoryInput() {
        if (tap(CLOSE_INVENTORY) || key(Input.Keys.I) || key(Input.Keys.ENTER) || back()) {
            screen = Screen.RUN;
            input.reset();
            updateMusic();
            return;
        }
        for (int i = 0; i <= run.weaponCount(); i++) {
            if (tap(weaponRow(i)) || key(Input.Keys.NUM_1 + i)) {
                if (run.equip(i == 0 ? null : run.ownedWeapon(i - 1)) && audio) chime.play(.39f);
                return;
            }
        }
    }

    private Rectangle weaponRow(int slot) {
        weaponRow.y = 374 - slot * 44;
        return weaponRow;
    }

    private void pauseInput() {
        if (tap(PRIMARY) || back() || key(Input.Keys.P) || key(Input.Keys.ENTER)) {
            screen = Screen.RUN;
            input.reset();
            updateMusic();
        } else if (tap(SECONDARY)) {
            mainMenu();
        } else if (tap(MUTE) || key(Input.Keys.M)) {
            toggleAudio();
        }
    }

    private void resultInput() {
        if (tap(PRIMARY) || key(Input.Keys.ENTER)) {
            closeRun();
            screen = Screen.DIFFICULTY;
            updateMusic();
        } else if (tap(SECONDARY) || back()) {
            mainMenu();
        }
    }

    private void mainMenu() {
        closeRun();
        screen = Screen.TITLE;
        updateMusic();
    }

    private void closeRun() {
        if (run != null) {
            run.close();
            run = null;
        }
    }

    private boolean tap(Rectangle button) {
        return Gdx.input.justTouched() && button.contains(input.pointer(0));
    }

    private boolean back() { return key(Input.Keys.ESCAPE) || key(Input.Keys.BACK); }

    private void toggleAudio() {
        audio = !audio;
        records.putBoolean("audio", audio).flush();
        updateMusic();
    }

    private void updateMusic() {
        if (!audio || screen == Screen.TITLE || screen == Screen.PAUSE || screen == Screen.INVENTORY) stopBossSounds();
        if (audio && screen != Screen.PAUSE && screen != Screen.INVENTORY && screen != Screen.DEAD) {
            music.setVolume(screen == Screen.RUN ? .42f : .22f);
            music.play();
        } else {
            music.pause();
        }
    }

    private void stopBossSounds() {
        for (Sound sound : bossSounds.values()) sound.stop();
    }

    private void soundEvents(float delta) {
        fireAudioDelay -= delta;
        hitAudioDelay -= delta;
        int events = run.events;
        run.events = 0;
        if (!audio) return;
        if ((events & DungeonRun.FIRE) != 0 && fireAudioDelay <= 0) {
            fire.play(.22f);
            fireAudioDelay = .13f;
        }
        if ((events & DungeonRun.HIT) != 0 && hitAudioDelay <= 0) {
            strike.play(.22f);
            hitAudioDelay = .10f;
        }
        if ((events & DungeonRun.HURT) != 0) hurt.play(.42f);
        if ((events & (DungeonRun.CLEAR | DungeonRun.UPGRADE | DungeonRun.SPECIAL)) != 0) chime.play(.39f);
        for (Map.Entry<BossCue, Sound> entry : bossSounds.entrySet()) {
            BossCue cue = entry.getKey();
            if ((events & cue.event) != 0) entry.getValue().play(cue.volume, 1.10f - .09f * (run.floor - 1), 0);
        }
    }

    private void title() {
        s.batch.begin();
        s.batch.setColor(Color.WHITE);
        s.batch.draw(s.cover, 0, 0, WIDTH, HEIGHT);
        s.batch.end();
        s.fill();
        s.shapes.rect(0, 0, 660, HEIGHT, cached("111316ef"), CLEAR, CLEAR, cached("111316ef"));
        s.rect(70, 454, 75, 2, GOLD);
        s.diamond(153, 455, 3.5f, GOLD);
        s.rect(PLAY, GOLD);
        if (mobile) s.frame(HELP.x, HELP.y, HELP.width, HELP.height, LINE, OVERLAY);
        s.frame(SOUND.x, SOUND.y, SOUND.width, SOUND.height, LINE, OVERLAY);
        s.end();
        s.batch.begin();
        s.text(s.title, "Полые", 66, 420, PAPER);
        s.text(s.title, "колокола", 66, 362, PAPER);
        s.text(s.small, "Под часовней ещё звонят колокола.", 72, 292, MUTED);
        s.text(s.small, "Спустись на пять этажей и заглуши их.", 72, 264, MUTED);
        s.label(PLAY, "Начать игру", INK);
        if (mobile) s.label(HELP, "Управление", PAPER);
        s.label(SOUND, audio ? "Звук включён" : "Звук выключен", MUTED);
        int best = records.getInteger("best", 0);
        if (best > 0) s.text(s.tiny, "Рекорд  ·  " + best + " комнат   Победы  ·  " + records.getInteger("wins", 0), 72, 55, GOLD);
        s.batch.end();
    }

    private void difficulty() {
        Color tint = cached(LEVELS[level].color);
        s.fill();
        s.shapes.rect(0, 0, WIDTH, HEIGHT, INK, INK, PANEL, PANEL);
        s.rect(39, 420, 881, 1, LINE);
        for (int i = 0; i < LEVEL_CARDS.length; i++) {
            Rectangle card = LEVEL_CARDS[i];
            Difficulty difficulty = LEVELS[i];
            Color accent = cached(difficulty.color);
            s.frame(card.x, card.y, card.width, card.height, i == level ? accent : LINE, i == level ? CARD : DUSK);
            if (i == level) s.rect(card.x, card.y + card.height - 4, card.width, 4, accent);
            float cx = card.x + card.width / 2;
            for (int marker = 0; marker < 3; marker++) {
                s.diamond(cx + (marker - 1) * 29, 345, 8, marker <= i ? accent : LINE);
            }
            s.rect(card.x + 28, 240, card.width - 56, 1, LINE);
        }
        s.rect(CHOOSE_HERO, tint);
        s.frame(BACK.x, BACK.y, BACK.width, BACK.height, LINE, PANEL);
        s.end();
        s.batch.begin();
        s.text(s.heading, "Сложность", 39, 501, PAPER);
        s.text(s.small, "Выбери здоровье и скорость врагов перед спуском", 41, 459, MUTED);
        for (int i = 0; i < LEVEL_CARDS.length; i++) {
            Rectangle card = LEVEL_CARDS[i];
            Difficulty difficulty = LEVELS[i];
            s.centered(s.heading, difficulty.label, card.x, 301, card.width, i == level ? PAPER : MUTED);
            Color accent = cached(difficulty.color);
            s.centered(s.small, "Здоровье  " + difficulty.healthPercent + "%", card.x, 215, card.width, accent);
            s.centered(s.small, "Скорость  " + difficulty.speedPercent + "%", card.x, 181, card.width, accent);
        }
        s.label(CHOOSE_HERO, "К выбору героя", INK);
        s.label(BACK, "Назад", PAPER);
        s.batch.end();
    }

    private void select() {
        Hero hero = HEROES[chosen];
        Color tint = cached(hero.color);
        s.fill();
        s.shapes.rect(0, 0, WIDTH, HEIGHT, INK, INK, PANEL, PANEL);
        s.rect(39, 438, 882, 1, LINE);
        for (int i = 0; i < CARDS.length; i++) {
            Rectangle card = CARDS[i];
            Hero candidate = HEROES[i];
            Color candidateTint = cached(candidate.color);
            s.frame(card.x, card.y, card.width, card.height, i == chosen ? candidateTint : LINE, i == chosen ? CARD : DUSK);
            if (i == chosen) s.rect(card.x, card.y + card.height - 4, card.width, 4, candidateTint);
            float cx = card.x + card.width / 2;
            s.disc(cx, 329, 43, i == chosen ? cached("65513f") : PANEL, 18);
            art.hero(candidate, cx, 327, 30, 0, menuTime + i);
        }
        s.frame(38, 84, 884, 114, LINE, DUSK);
        s.rect(38, 84, 3, 114, tint);
        s.rect(DESCEND, GOLD);
        s.frame(BACK.x, BACK.y, BACK.width, BACK.height, LINE, PANEL);
        s.end();
        s.batch.begin();
        s.text(s.heading, "Выбор героя", 39, 501, PAPER);
        s.text(s.tiny, "У каждого героя своя атака и активное умение", 41, 459, MUTED);
        s.text(s.small, "Сложность · " + LEVELS[level].label, 740, 481, cached(LEVELS[level].color));
        for (int i = 0; i < CARDS.length; i++) {
            Rectangle card = CARDS[i];
            s.centered(s.medium, HEROES[i].name, card.x, 277, card.width, i == chosen ? PAPER : MUTED);
            s.centered(s.tiny, HEROES[i].health + " здоровья", card.x, 248, card.width, cached(HEROES[i].color));
        }
        s.text(s.medium, hero.name, 59, 178, tint);
        s.text(s.small, hero.attack, 59, 147, PAPER);
        s.text(s.small, hero.ability + "   ·   " + (int) hero.cooldown + " с", 59, 120, MUTED);
        s.label(DESCEND, "Войти в подземелье", INK);
        s.label(BACK, "Назад", PAPER);
        s.batch.end();
    }

    private void help() {
        s.fill();
        s.rect(0, 0, WIDTH, HEIGHT, INK);
        s.frame(39, 82, 882, 344, LINE, DUSK);
        s.frame(BACK.x, BACK.y, BACK.width, BACK.height, LINE, PANEL);
        s.end();
        s.batch.begin();
        s.text(s.heading, "Управление", 39, 501, PAPER);
        s.centered(s.medium, "Сенсорный экран", 39, 384, 882, GOLD);
        s.centered(s.small, "Левый палец — движение", 39, 341, 882, PAPER);
        s.centered(s.small, "Правый палец — прицеливание и атака", 39, 310, 882, PAPER);
        s.centered(s.small, "Просто удерживай справа для автоатаки", 39, 279, 882, PAPER);
        s.centered(s.small, "Кнопка «Умение» — способность героя", 39, 248, 882, PAPER);
        s.centered(s.small, "Кнопка «Действие» появляется у предметов", 39, 217, 882, PAPER);
        s.text(s.tiny, "Двери открываются после двух волн врагов. Победи босса, чтобы открыть лестницу.", 66, 129, MUTED);
        s.label(BACK, "Назад", PAPER);
        s.batch.end();
    }

    private void drawInventory() {
        s.fill();
        s.rect(0, 0, WIDTH, HEIGHT, SHADOW);
        s.frame(59, 29, 842, 484, LINE, OVERLAY);
        s.rect(59, 510, 842, 3, GOLD);
        s.rect(83, 454, 794, 1, LINE);
        for (int i = 0; i <= run.weaponCount(); i++) {
            Rectangle row = weaponRow(i);
            Item item = i == 0 ? null : run.ownedWeapon(i - 1);
            boolean equipped = run.weapon() == item;
            s.frame(row.x, row.y, row.width, row.height, equipped ? GOLD : LINE, equipped ? cached("3c3128") : CARD);
        }
        for (int i = 0; i < relics.size(); i++) {
            s.frame(503, 366 - i * 54, 374, 49, LINE, CARD);
        }
        s.rect(CLOSE_INVENTORY, GOLD);
        s.end();

        s.batch.begin();
        s.text(s.heading, "Инвентарь", 83, 493, PAPER);
        s.centered(s.small, run.hero.name + "   ·   Этаж " + run.floor + " / " + FLOOR_COUNT + "   ·   Монеты " + run.coins,
            503, 479, 374, MUTED);
        s.text(s.medium, "Оружие", 83, 440, GOLD);
        s.text(s.medium, "Улучшения", 503, 440, GOLD);
        s.text(s.tiny, "Навык · " + (int) run.hero.cooldown + " с", 752, 436, MUTED);
        if (relics.isEmpty()) {
            s.text(s.small, "Улучшений пока нет", 503, 393, MUTED);
        }
        for (int i = 0; i <= run.weaponCount(); i++) {
            Rectangle row = weaponRow(i);
            Item item = i == 0 ? null : run.ownedWeapon(i - 1);
            String name = item == null ? "Стартовая атака" : item.name;
            String description = item == null ? run.hero.attack : item.description;
            s.text(s.small, name, row.x + 12, row.y + 35, item == null ? PAPER : cached(item.color));
            s.text(s.tiny, description, row.x + 12, row.y + 17, MUTED);
            boolean equipped = run.weapon() == item;
            s.centered(s.tiny, equipped ? "Экипировано" : "Выбрать", row.x + 284, row.y + 26, 105,
                equipped ? GOLD : PAPER);
        }
        int i = 0;
        for (Map.Entry<Item, Integer> entry : relics.entrySet()) {
            Item item = entry.getKey();
            float y = 366 - i * 54;
            int count = entry.getValue();
            String quantity = count > 1 ? " ×" + count : "";
            s.text(s.small, item.name + quantity, 515, y + 39, cached(item.color));
            s.text(s.tiny, item.description, 515, y + 19, PAPER);
            i++;
        }
        s.label(CLOSE_INVENTORY, "Продолжить", INK);
        s.batch.end();
    }

    private void overlay() {
        boolean paused = screen == Screen.PAUSE;
        s.fill();
        s.rect(0, 0, WIDTH, HEIGHT, SHADOW);
        s.frame(268, 43, 424, 407, LINE, OVERLAY);
        s.rect(268, 448, 424, 2, screen == Screen.WON ? MOSS : GOLD);
        s.diamond(480, 402, 14, screen == Screen.DEAD ? RED : GOLD);
        s.diamond(480, 402, 5, PAPER);
        s.rect(PRIMARY, GOLD);
        s.frame(SECONDARY.x, SECONDARY.y, SECONDARY.width, SECONDARY.height, LINE, PANEL);
        if (paused) s.frame(MUTE.x, MUTE.y, MUTE.width, MUTE.height, LINE, PANEL);
        s.end();
        s.batch.begin();
        String title = paused ? "Пауза" : run.won ? "Колокола умолкли" : "Твой спуск окончен";
        s.centered(s.heading, title, 268, 358, 424, PAPER);
        s.centered(s.small, run.hero.name + "   ·   " + run.difficulty.label + "   ·   Этаж " + run.floor + " / " + FLOOR_COUNT,
            268, 302, 424, GOLD);
        s.centered(s.small, "Комнат очищено: " + run.roomsCleared + "     Врагов побеждено: " + run.killed,
            268, 271, 424, MUTED);
        if (run.won) s.centered(s.small, "Последний колокол погас.", 268, 240, 424, MOSS);
        s.label(PRIMARY, paused ? "Продолжить" : "Новый спуск", INK);
        s.label(SECONDARY, "Главное меню", PAPER);
        if (paused) s.label(MUTE, audio ? "Звук включён" : "Звук выключен", MUTED);
        s.batch.end();
    }

    private void pauseRun() {
        if (screen == Screen.RUN) screen = Screen.PAUSE;
        updateMusic();
    }

    @Override public void pause() {
        if (screen == Screen.RUN) screen = Screen.PAUSE;
        music.pause();
        stopBossSounds();
    }

    @Override public void resume() { updateMusic(); }

    @Override public void dispose() {
        closeRun();
        music.dispose(); fire.dispose(); strike.dispose(); hurt.dispose(); chime.dispose();
        for (Sound sound : bossSounds.values()) sound.dispose();
        s.close();
    }
}

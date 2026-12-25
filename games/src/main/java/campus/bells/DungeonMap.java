package campus.bells;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Random;

final class DungeonMap {
    private static final List<Item> RELICS = List.of(Item.EMBER, Item.SILVER, Item.HEART, Item.FEATHER, Item.FORK);
    enum Kind { ENTRY, FIGHT, TREASURE, SHOP, BOSS }

    enum Dir {
        NORTH(0, 1), EAST(1, 0), SOUTH(0, -1), WEST(-1, 0);

        final int dx;
        final int dy;

        Dir(int dx, int dy) { this.dx = dx; this.dy = dy; }
        Dir opposite() { return values()[(ordinal() + 2) % 4]; }
    }

    enum Item {
        EMBER("Ядро пламени", "+25% урона", "f1a45c"),
        SILVER("Быстрое серебро", "+20% к темпу атаки", "88dad2"),
        HEART("Янтарное сердце", "+2 к запасу здоровья", "f08779"),
        FEATHER("Перо пепла", "+18% к скорости", "e2b9ee"),
        FORK("Двойное жало", "Дополнительный снаряд", "f3db8e"),
        CROSSBOW("Искровой арбалет", "Быстрые пробивные болты", "f0a766",
            new Weapon(9, .29f, 1, .13f, 592, 4, 27, 1.16f, false, 2)),
        SCEPTER("Гулкий жезл", "Тройной залп тяжёлых сфер", "b8adf1",
            new Weapon(9, .46f, 3, .13f, 414, 7, 18, 1.15f, false, 0)),
        PISTOL("Медный пистоль", "Частые прицельные выстрелы", "e6ce86",
            new Weapon(8, .14f, 1, .11f, 665, 3.5f, 13, .90f, false, 0)),
        FROST_STAFF("Посох инея", "Крупные сферы замедляют врагов", "8ed4f3",
            new Weapon(10, .42f, 1, .16f, 390, 9, 33, 1.3f, true, 0)),
        SCATTERGUN("Костяное ружьё", "Веер дроби на близкой дистанции", "dfb5a2",
            new Weapon(10, .57f, 7, .20f, 480, 4.5f, 15, .41f, false, 0)),
        BOMBARD("Пепельная бомбарда", "Тяжёлое ядро пробивает строй", "ee8775",
            new Weapon(12, .72f, 1, .17f, 305, 13, 61, 1.5f, false, 3)),
        POTION("Зелье", "Лечит 3 раны", "ef8792");

        final String name;
        final String description;
        final String color;
        final Weapon weapon;

        Item(String name, String description, String color) {
            this(name, description, color, null);
        }

        Item(String name, String description, String color, Weapon weapon) {
            this.name = name;
            this.description = description;
            this.color = color;
            this.weapon = weapon;
        }

        boolean weapon() { return weapon != null; }
    }

    static final class Weapon {
        final int price, count, pierce;
        final float cooldown, spread, speed, radius, damage, life;
        final boolean freeze;

        Weapon(int price, float cooldown, int count, float spread, float speed, float radius,
               float damage, float life, boolean freeze, int pierce) {
            this.price = price;
            this.cooldown = cooldown;
            this.count = count;
            this.spread = spread;
            this.speed = speed;
            this.radius = radius;
            this.damage = damage;
            this.life = life;
            this.freeze = freeze;
            this.pierce = pierce;
        }
    }

    static final class Offer {
        final Item item;
        boolean sold;

        Offer(Item item) { this.item = item; }
    }

    static final class Room {
        final Kind kind;
        final int x;
        final int y;
        final int layout;
        final long seed;
        final EnumMap<Dir, Room> doors = new EnumMap<>(Dir.class);
        boolean visited;
        boolean cleared;
        boolean looted;
        Item reward;
        List<Offer> offers = List.of();

        Room(Kind kind, int x, int y, Random random) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            layout = random.nextInt(4);
            seed = random.nextLong();
            cleared = kind != Kind.FIGHT && kind != Kind.BOSS;
        }
    }

    final List<Room> rooms = new ArrayList<>();
    final Room entry;
    final Room boss;
    private final Random random;
    private final int rotation;
    private final int mirror;

    DungeonMap(long seed, int floor, List<Item> ownedWeapons) {
        random = new Random(seed + floor * 317_093L);
        rotation = random.nextInt(4);
        mirror = random.nextBoolean() ? 1 : -1;
        entry = new Room(Kind.ENTRY, 0, 0, random);
        rooms.add(entry);
        Room first = add(entry, Dir.NORTH, Kind.FIGHT);
        Room second = add(first, Dir.EAST, Kind.FIGHT);
        Room third = add(second, Dir.NORTH, Kind.FIGHT);
        Room fourth = add(third, Dir.EAST, Kind.FIGHT);
        Room last = floor > 1 ? add(fourth, Dir.EAST, Kind.FIGHT) : fourth;
        if (floor >= 4) last = add(last, Dir.NORTH, Kind.FIGHT);
        if (floor >= 5) last = add(last, Dir.EAST, Kind.FIGHT);
        boss = add(last, Dir.NORTH, Kind.BOSS);

        Room shrine = add(first, Dir.WEST, Kind.TREASURE);
        shrine.reward = RELICS.get(random.nextInt(RELICS.size()));
        Room shop = add(second, Dir.SOUTH, Kind.SHOP);
        List<Item> weapons = new ArrayList<>();
        for (Item item : Item.values()) if (item.weapon()) weapons.add(item);
        Collections.shuffle(weapons, new Random(seed ^ 0xD11C_3A59L));
        int firstWeapon = ((floor - 1) * 2) % weapons.size();
        Collections.rotate(weapons, -firstWeapon);
        if (floor > weapons.size() / 2) weapons.sort(Comparator.comparing(ownedWeapons::contains));
        List<Item> relics = new ArrayList<>(RELICS);
        Item firstRelic = relics.remove(random.nextInt(relics.size()));
        Item secondRelic = relics.get(random.nextInt(relics.size()));
        shop.offers = List.of(new Offer(Item.POTION), new Offer(firstRelic), new Offer(secondRelic),
            new Offer(weapons.get(0)), new Offer(weapons.get(1)));
        Room branch = add(fourth, Dir.SOUTH, Kind.FIGHT);
        if (floor >= 3) {
            Room secret = add(branch, Dir.EAST, Kind.TREASURE);
            secret.reward = RELICS.get(random.nextInt(RELICS.size()));
        }
    }

    private Room add(Room parent, Dir fromParent, Kind kind) {
        Dir direction = Dir.values()[Math.floorMod(fromParent.ordinal() * mirror + rotation, 4)];
        Room child = new Room(kind, parent.x + direction.dx, parent.y + direction.dy, random);
        parent.doors.put(direction, child);
        child.doors.put(direction.opposite(), parent);
        rooms.add(child);
        return child;
    }
}

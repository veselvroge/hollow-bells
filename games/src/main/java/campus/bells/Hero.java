package campus.bells;

enum Hero {
    LANTERN("Фонарь", "ФАКЕЛ", "Огненные снаряды", "Вспышка выжигает врагов рядом", "edaa62", 7, 201, .32f, 20, 7),
    NEEDLE("Игла", "ШИП", "Частые пробивающие дротики", "Рывок и 1 секунда неуязвимости", "7dd5bd", 6, 248, .20f, 12, 4),
    FLINT("Кремень", "ЩИТ", "Залп из пяти осколков", "Щит на четыре секунды", "e28378", 9, 176, .55f, 10, 13),
    FROST("Мороз", "ИНЕЙ", "Ледяные сферы замедляют цель", "Останавливает врагов на две секунды", "9fbcff", 7, 192, .45f, 31, 8),
    CHOIR("Хор", "ЗВОН", "Два звуковых снаряда за выстрел", "Лечит одну рану и выпускает волну", "e4b7f0", 8, 193, .37f, 12, 12);

    final String name;
    final String sign;
    final String attack;
    final String ability;
    final String color;
    final int health;
    final float speed;
    final float fireDelay;
    final int damage;
    final float cooldown;

    Hero(String name, String sign, String attack, String ability, String color,
         int health, float speed, float fireDelay, int damage, float cooldown) {
        this.name = name;
        this.sign = sign;
        this.attack = attack;
        this.ability = ability;
        this.color = color;
        this.health = health;
        this.speed = speed;
        this.fireDelay = fireDelay;
        this.damage = damage;
        this.cooldown = cooldown;
    }
}

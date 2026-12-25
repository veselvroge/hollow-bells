package campus.bells;

enum Difficulty {
    EASY("Лёгкая", 80, 85, "9fc9a9"),
    NORMAL("Обычная", 100, 100, "edb975"),
    HARD("Высокая", 135, 120, "e17865");

    final String label;
    final int healthPercent;
    final int speedPercent;
    final String color;

    Difficulty(String label, int healthPercent, int speedPercent, String color) {
        this.label = label;
        this.healthPercent = healthPercent;
        this.speedPercent = speedPercent;
        this.color = color;
    }

    int scaleHealth(int baseHealth) { return Math.round(baseHealth * healthPercent / 100f); }
    float speedMultiplier() { return speedPercent / 100f; }
}

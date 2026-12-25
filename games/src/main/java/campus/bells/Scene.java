package campus.bells;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;

import java.util.HashMap;
import java.util.Map;

final class Scene implements AutoCloseable {
    static final int WIDTH = 960, HEIGHT = 540;
    static final Color INK = color("111316"), PAPER = color("f4debd"), MUTED = color("c1ad94");
    static final Color GOLD = color("edb975"), RED = color("e17865"), MOSS = color("94bdac");
    static final Color PANEL = color("202426"), LINE = color("645447"), SHADOW = color("08080cb5");
    static final String CYRILLIC = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя—–«»·×→↑↓←✓";
    private static final Map<String, Color> COLORS = new HashMap<>();

    final FitViewport viewport = new FitViewport(WIDTH, HEIGHT);
    final ShapeRenderer shapes = new ShapeRenderer(6500);
    final SpriteBatch batch = new SpriteBatch();
    final BitmapFont tiny, small, medium, heading, title;
    final Texture cover;
    private final GlyphLayout layout = new GlyphLayout();

    Scene() {
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal("fonts/Rubik.ttf"));
        tiny = font(generator, 13);
        small = font(generator, 16);
        medium = font(generator, 21);
        heading = font(generator, 33);
        title = font(generator, 54);
        generator.dispose();
        cover = new Texture(Gdx.files.internal("art/crypt.png"));
        cover.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
    }

    static Color color(String hex) { return Color.valueOf(hex); }
    static Color cached(String hex) { return COLORS.computeIfAbsent(hex, Scene::color); }

    private BitmapFont font(FreeTypeFontGenerator generator, int size) {
        FreeTypeFontGenerator.FreeTypeFontParameter spec = new FreeTypeFontGenerator.FreeTypeFontParameter();
        spec.size = size;
        spec.characters = FreeTypeFontGenerator.DEFAULT_CHARS + CYRILLIC;
        spec.magFilter = Texture.TextureFilter.Linear;
        spec.minFilter = Texture.TextureFilter.Linear;
        return generator.generateFont(spec);
    }

    void begin() {
        ScreenUtils.clear(INK);
        viewport.apply();
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(viewport.getCamera().combined);
        batch.setProjectionMatrix(viewport.getCamera().combined);
    }

    void fill() {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
    }

    void end() { shapes.end(); }

    void rect(float x, float y, float w, float h, Color tone) {
        shapes.setColor(tone);
        shapes.rect(x, y, w, h);
    }

    void rect(Rectangle box, Color tone) { rect(box.x, box.y, box.width, box.height, tone); }

    void frame(float x, float y, float w, float h, Color line, Color interior) {
        rect(x, y, w, h, line);
        rect(x + 1, y + 1, w - 2, h - 2, interior);
    }

    void disc(float x, float y, float radius, Color tone, int sides) {
        shapes.setColor(tone);
        shapes.circle(x, y, radius, sides);
    }

    void oval(float x, float y, float w, float h, Color tone) {
        shapes.setColor(tone);
        shapes.ellipse(x - w / 2, y - h / 2, w, h, 22);
    }

    void triangle(float ax, float ay, float bx, float by, float cx, float cy, Color tone) {
        shapes.setColor(tone);
        shapes.triangle(ax, ay, bx, by, cx, cy);
    }

    void stroke(float ax, float ay, float bx, float by, float width, Color tone) {
        shapes.setColor(tone);
        shapes.rectLine(ax, ay, bx, by, width);
    }

    void diamond(float x, float y, float radius, Color tone) {
        triangle(x - radius, y, x + radius, y, x, y + radius, tone);
        triangle(x - radius, y, x + radius, y, x, y - radius, tone);
    }

    void text(BitmapFont font, String content, float x, float y, Color color) {
        font.setColor(color);
        font.draw(batch, content, x, y);
    }

    void text(BitmapFont font, String content, float x, float y, float width, int alignment, Color color) {
        layout.setText(font, content, color, width, alignment, false);
        font.draw(batch, layout, x, y);
    }

    void centered(BitmapFont font, String content, float x, float y, float w, Color tint) {
        text(font, content, x, y, w, Align.center, tint);
    }

    void label(Rectangle rect, String label, Color tint) {
        centered(small, label, rect.x, rect.y + rect.height / 2 + 5.5f, rect.width, tint);
    }

    @Override public void close() {
        tiny.dispose(); small.dispose(); medium.dispose(); heading.dispose(); title.dispose();
        cover.dispose(); shapes.dispose(); batch.dispose();
    }
}

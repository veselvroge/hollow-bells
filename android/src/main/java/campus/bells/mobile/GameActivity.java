package campus.bells.mobile;

import android.os.Bundle;
import campus.bells.HollowBells;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;

public final class GameActivity extends AndroidApplication {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        AndroidApplicationConfiguration configuration = new AndroidApplicationConfiguration();
        configuration.useImmersiveMode = true;
        initialize(new HollowBells(), configuration);
    }
}

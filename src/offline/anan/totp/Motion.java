package offline.anan.totp;

import android.animation.*;
import android.view.View;
import android.view.animation.PathInterpolator;

/** Short, interruptible transitions. Never animate a previous code or secret out. */
final class Motion {
    private static final PathInterpolator SETTLE = new PathInterpolator(.18f,.82f,.24f,1f);

    static boolean enabled(){ return ValueAnimator.areAnimatorsEnabled(); }

    static void reset(View v){
        v.animate().cancel();
        v.setAlpha(1f);
        v.setTranslationY(0f);
    }

    static void enter(View v,int distance,int duration,int delay,float initialAlpha){
        reset(v);
        if(!enabled())return;
        v.setAlpha(initialAlpha);
        v.setTranslationY(distance);
        v.animate().alpha(1f).translationY(0f).setInterpolator(SETTLE)
            .setStartDelay(delay).setDuration(duration).start();
    }
    private static Animator scale(float value,int ms){
        ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder((Object)null,
            PropertyValuesHolder.ofFloat(View.SCALE_X,value),
            PropertyValuesHolder.ofFloat(View.SCALE_Y,value));
        a.setDuration(ms);a.setInterpolator(SETTLE);
        return a;
    }
    static void press(View v){
        if(!enabled())return;
        StateListAnimator states=new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},scale(.972f,85));
        states.addState(new int[]{},scale(1f,155));
        v.setStateListAnimator(states);
    }
}

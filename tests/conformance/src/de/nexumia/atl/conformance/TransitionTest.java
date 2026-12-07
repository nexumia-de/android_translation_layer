package de.nexumia.atl.conformance;

import android.test.AndroidTestCase;
import android.transition.ChangeBounds;
import android.transition.Slide;
import android.transition.Transition;
import android.transition.TransitionSet;
import android.view.Gravity;
import android.view.View;

/** AndroidX fragments clone the transitions an app sets and run the copies. */
public class TransitionTest extends AndroidTestCase {
	public void testCloneKeepsClassAndSettings() {
		Slide slide = new Slide(Gravity.END);
		slide.setDuration(300);
		View target = new View(getContext());
		slide.addTarget(target);
		Transition clone = slide.clone();
		assertNotSame(slide, clone);
		assertTrue(clone instanceof Slide);
		assertEquals(Gravity.END, ((Slide)clone).getSlideEdge());
		assertEquals(300, clone.getDuration());
		assertEquals(1, clone.getTargets().size());
		assertSame(target, clone.getTargets().get(0));
		clone.removeTarget(target);
		assertEquals(1, slide.getTargets().size());
	}

	public void testSetCloneCopiesChildren() {
		TransitionSet set = new TransitionSet();
		Slide slide = new Slide();
		set.addTransition(slide);
		set.addTransition(new ChangeBounds());
		TransitionSet clone = (TransitionSet)set.clone();
		assertEquals(2, clone.getTransitionCount());
		assertTrue(clone.getTransitionAt(0) instanceof Slide);
		assertNotSame(slide, clone.getTransitionAt(0));
		assertTrue(clone.getTransitionAt(1) instanceof ChangeBounds);
		set.addTransition(new Slide());
		assertEquals(2, clone.getTransitionCount());
	}
}

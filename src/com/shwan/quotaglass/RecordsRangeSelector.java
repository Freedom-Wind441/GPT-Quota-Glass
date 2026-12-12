package com.shwan.quotaglass;

import android.content.Context;

import java.util.function.Predicate;

/** Record ranges use the same glass selection behavior as personalization. */
final class RecordsRangeSelector extends GlassSegmentedControl {

    RecordsRangeSelector(Context context, boolean seven, Predicate<Boolean> change) {
        super(context, new String[] {"今天", "近七天"}, seven ? 1 : 0, n -> change.test(n == 1));
    }
}

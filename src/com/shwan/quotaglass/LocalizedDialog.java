package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListAdapter;
import android.widget.TextView;

final class LocalizedDialog extends AlertDialog.Builder {

    LocalizedDialog(Context c) {
        super(c);
    }

    String t(CharSequence s) {
        return UiStrings.t(getContext(), s);
    }

    @Override
    public AlertDialog.Builder setTitle(CharSequence s) {
        return super.setTitle(t(s));
    }

    @Override
    public AlertDialog.Builder setMessage(CharSequence s) {
        return super.setMessage(t(s));
    }

    @Override
    public AlertDialog.Builder setPositiveButton(
            CharSequence s, DialogInterface.OnClickListener l) {
        return super.setPositiveButton(t(s), feedback(l, DialogInterface.BUTTON_POSITIVE, false));
    }

    @Override
    public AlertDialog.Builder setNegativeButton(
            CharSequence s, DialogInterface.OnClickListener l) {
        return super.setNegativeButton(t(s), feedback(l, DialogInterface.BUTTON_NEGATIVE, false));
    }

    @Override
    public AlertDialog.Builder setNeutralButton(CharSequence s, DialogInterface.OnClickListener l) {
        return super.setNeutralButton(t(s), feedback(l, DialogInterface.BUTTON_NEUTRAL, false));
    }

    @Override
    public AlertDialog.Builder setItems(CharSequence[] items, DialogInterface.OnClickListener l) {
        return super.setAdapter(items(items, false), feedback(l, 0, true));
    }

    @Override
    public AlertDialog.Builder setSingleChoiceItems(
            CharSequence[] items, int checked, DialogInterface.OnClickListener l) {
        return super.setSingleChoiceItems(items(items, true), checked, feedback(l, 0, true));
    }

    private DialogInterface.OnClickListener feedback(
            DialogInterface.OnClickListener listener, int button, boolean selection) {
        return (dialog, which) -> {
            if (dialog instanceof AlertDialog) {
                AlertDialog d = (AlertDialog) dialog;
                View target = selection ? d.getListView() : d.getButton(button);
                if (selection) UiHaptics.select(target);
                else if (button == DialogInterface.BUTTON_POSITIVE) UiHaptics.confirm(target);
                else UiHaptics.tap(target);
            }
            if (listener != null) listener.onClick(dialog, which);
        };
    }

    // ListView rows are created after dialog decoration and may be recycled later.
    private ListAdapter items(CharSequence[] labels, boolean single) {
        return new ArrayAdapter<CharSequence>(
                getContext(),
                single
                        ? android.R.layout.select_dialog_singlechoice
                        : android.R.layout.select_dialog_item,
                android.R.id.text1,
                UiStrings.items(getContext(), labels)) {

            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                View row = super.getView(position, recycled, parent);
                TextView text = (TextView) row.findViewById(android.R.id.text1);
                UiStyle.font(text);
                text.setTextColor(new ThemeColors(getContext()).fg);
                return row;
            }
        };
    }
}

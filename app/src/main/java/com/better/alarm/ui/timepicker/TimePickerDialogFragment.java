/*
 * Copyright (C) 2012 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License
 */

package com.better.alarm.ui.timepicker;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import com.better.alarm.R;
import com.better.alarm.bootstrap.InjectKt;
import com.better.alarm.ui.themes.DynamicThemeHandler;
import com.better.alarm.util.Optional;
import io.reactivex.Single;
import io.reactivex.SingleEmitter;
import io.reactivex.SingleOnSubscribe;
import io.reactivex.annotations.NonNull;
import io.reactivex.disposables.Disposable;
import io.reactivex.disposables.Disposables;
import io.reactivex.functions.Cancellable;
import java.util.Calendar;

/** Dialog to set alarm time. */
public class TimePickerDialogFragment extends DialogFragment {
  private final DynamicThemeHandler dynamicThemeHandler =
      InjectKt.javaInject(DynamicThemeHandler.class);
  private TimePicker mPicker;
  private SingleEmitter<Optional<PickedTime>> emitter;
  private Disposable disposable = Disposables.disposed();

  /**
   * @return
   */
  public static TimePickerDialogFragment newInstance() {
    final TimePickerDialogFragment frag = new TimePickerDialogFragment();
    Bundle args = new Bundle();
    frag.setArguments(args);
    return frag;
  }

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    setStyle(DialogFragment.STYLE_NO_TITLE, dynamicThemeHandler.pickerTheme());
  }

  @Override
  public View onCreateView(
      LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {

    View v = inflater.inflate(R.layout.time_picker_dialog, null);

    Button set = (Button) v.findViewById(R.id.set_button);
    Button cancel = (Button) v.findViewById(R.id.cancel_button);
    cancel.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View view) {
            notifyOnCancelListener();
            dismiss();
          }
        });

    mPicker = (TimePicker) v.findViewById(R.id.time_picker);
    disposable = mPicker.setSetButton(set);

    // Quick time buttons
    Button quickButton1 = (Button) v.findViewById(R.id.quick_time_button_1);
    Button quickButton2 = (Button) v.findViewById(R.id.quick_time_button_2);
    Button quickButton3 = (Button) v.findViewById(R.id.quick_time_button_3);

    // Get configured quick minutes from prefs
    com.better.alarm.data.Prefs prefs =
        InjectKt.javaInject(com.better.alarm.data.Prefs.class);
    java.util.List<Integer> quickMinutes = prefs.quickAlarmMinutes();

    // Set quick button texts
    String format = v.getContext().getResources().getString(R.string.quick_time_button_format);
    if (quickMinutes.size() > 0) {
      quickButton1.setText(String.format(format, quickMinutes.get(0)));
    }
    if (quickMinutes.size() > 1) {
      quickButton2.setText(String.format(format, quickMinutes.get(1)));
    }
    if (quickMinutes.size() > 2) {
      quickButton3.setText(String.format(format, quickMinutes.get(2)));
    }

    // Set click listeners for quick time buttons
    quickButton1.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View view) {
            PickedTime picked = pickQuickTime(prefs, quickMinutes.get(0));
            emitAndDismiss(picked);
          }
        });

    quickButton2.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View view) {
            PickedTime picked = pickQuickTime(prefs, quickMinutes.get(1));
            emitAndDismiss(picked);
          }
        });

    quickButton3.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View view) {
            PickedTime picked = pickQuickTime(prefs, quickMinutes.get(2));
            emitAndDismiss(picked);
          }
        });

    set.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View view) {
            PickedTime picked = new PickedTime(mPicker.getHours(), mPicker.getMinutes());
            if (emitter != null) {
              emitter.onSuccess(Optional.of(picked));
            }
            dismiss();
          }
        });
    return v;
  }

  @Override
  public void onCancel(DialogInterface dialog) {
    notifyOnCancelListener();
    super.onCancel(dialog);
  }

  private void notifyOnCancelListener() {
    if (emitter != null) {
      emitter.onSuccess(Optional.<PickedTime>absent());
    }
  }

  private PickedTime pickQuickTime(
      com.better.alarm.data.Prefs prefs, int minutesOffset) {
    Calendar cal = Calendar.getInstance();
    cal.add(Calendar.MINUTE, minutesOffset);
    return new PickedTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE));
  }

  private void emitAndDismiss(PickedTime picked) {
    if (emitter != null) {
      emitter.onSuccess(Optional.of(picked));
    }
    dismiss();
  }

  private void setEmitter(SingleEmitter<Optional<PickedTime>> emitter) {
    this.emitter = emitter;
  }

  public static Single<Optional<PickedTime>> showTimePicker(final FragmentManager fragmentManager) {
    return Single.create(
        new SingleOnSubscribe<Optional<PickedTime>>() {
          @Override
          public void subscribe(@NonNull SingleEmitter<Optional<PickedTime>> emitter)
              throws Exception {
            final FragmentTransaction ft = fragmentManager.beginTransaction();
            final Fragment prev = fragmentManager.findFragmentByTag("time_dialog");
            if (prev != null) {
              ft.remove(prev);
            }

            final TimePickerDialogFragment fragment = TimePickerDialogFragment.newInstance();

            try {
              fragment.show(ft, "time_dialog");
              fragment.setEmitter(emitter);
              emitter.setCancellable(
                  new Cancellable() {
                    @Override
                    public void cancel() throws Exception {
                      if (fragment.isAdded()) {
                        fragment.dismiss();
                      }
                    }
                  });
            } catch (IllegalStateException e) {
              emitter.onSuccess(Optional.<PickedTime>absent());
            }
          }
        });
  }

  @Override
  public void onDestroy() {
    super.onDestroy();
    disposable.dispose();
  }
}

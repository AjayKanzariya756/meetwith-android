package com.example.zoom_clone.ui.meetings;

import android.app.AlarmManager;
import android.app.DatePickerDialog;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.zoom_clone.data.FirebaseManager;
import com.example.zoom_clone.databinding.ActivityScheduleMeetingBinding;
import com.example.zoom_clone.models.MeetUser;
import com.example.zoom_clone.receivers.MeetingReminderReceiver;
import com.example.zoom_clone.utils.DateTimeUtils;
import com.example.zoom_clone.utils.MeetingLinkUtils;

import java.util.Calendar;
import java.util.Random;

public class ScheduleMeetingActivity extends AppCompatActivity {

    private static final int MAX_SCHEDULE_DAYS = 30;

    private ActivityScheduleMeetingBinding binding;
    private FirebaseManager firebaseManager;
    private final Calendar scheduledCalendar = Calendar.getInstance();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityScheduleMeetingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        firebaseManager = FirebaseManager.getInstance();

        // Default to 1 hour in the future so users start with a valid upcoming slot
        scheduledCalendar.add(Calendar.HOUR_OF_DAY, 1);
        scheduledCalendar.set(Calendar.SECOND, 0);
        scheduledCalendar.set(Calendar.MILLISECOND, 0);
        updateDateTimeLabel();

        binding.btnSelectDate.setOnClickListener(v -> {
            DatePickerDialog dialog = new DatePickerDialog(
                    this,
                    (view, year, month, dayOfMonth) -> {
                        scheduledCalendar.set(Calendar.YEAR, year);
                        scheduledCalendar.set(Calendar.MONTH, month);
                        scheduledCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                        updateDateTimeLabel();
                    },
                    scheduledCalendar.get(Calendar.YEAR),
                    scheduledCalendar.get(Calendar.MONTH),
                    scheduledCalendar.get(Calendar.DAY_OF_MONTH)
            );
            dialog.getDatePicker().setMinDate(System.currentTimeMillis());
            dialog.getDatePicker().setMaxDate(getMaxScheduleTimeMs());
            dialog.show();
        });

        binding.btnSelectTime.setOnClickListener(v -> {
            TimePickerDialog dialog = new TimePickerDialog(
                    this,
                    (view, hourOfDay, minute) -> {
                        scheduledCalendar.set(Calendar.HOUR_OF_DAY, hourOfDay);
                        scheduledCalendar.set(Calendar.MINUTE, minute);
                        scheduledCalendar.set(Calendar.SECOND, 0);
                        scheduledCalendar.set(Calendar.MILLISECOND, 0);
                        updateDateTimeLabel();
                    },
                    scheduledCalendar.get(Calendar.HOUR_OF_DAY),
                    scheduledCalendar.get(Calendar.MINUTE),
                    false
            );
            dialog.show();
        });

        binding.btnConfirmSchedule.setOnClickListener(v -> {
            String topic = binding.etScheduleTopic.getText() != null
                    ? binding.etScheduleTopic.getText().toString().trim()
                    : "Scheduled Conference";
            String password = binding.etSchedulePassword.getText() != null
                    ? binding.etSchedulePassword.getText().toString().trim()
                    : "";

            if (topic.isEmpty()) {
                topic = "Scheduled Conference";
            }

            if (scheduledCalendar.getTimeInMillis() <= System.currentTimeMillis()) {
                Toast.makeText(this, "Please select a future date and time", Toast.LENGTH_SHORT).show();
                return;
            }

            if (scheduledCalendar.getTimeInMillis() > getMaxScheduleTimeMs()) {
                Toast.makeText(this, "You can only schedule meetings within the next 30 days", Toast.LENGTH_SHORT).show();
                return;
            }

            MeetUser user = firebaseManager.getCurUser();
            final String meetingId;
            if (binding.switchSchedulePersonalId.isChecked() && user != null && !user.getMeetingId().isEmpty()) {
                meetingId = user.getMeetingId();
            } else {
                meetingId = String.format("%010d", Math.abs(new Random().nextLong() % 10000000000L));
            }

            final String finalTopic = topic;
            final String finalPassword = password;
            final long scheduledTime = scheduledCalendar.getTimeInMillis();
            final String formattedDateTime = getFormattedSelectedDateTime();

            setLoading(true);
            firebaseManager.createUpcomingMeeting(meetingId, finalTopic, finalPassword, String.valueOf(scheduledTime))
                    .addOnSuccessListener(ref -> {
                        setLoading(false);
                        scheduleReminder(finalTopic, meetingId, scheduledTime);
                        showScheduledDialog(finalTopic, meetingId, finalPassword, formattedDateTime);
                    })
                    .addOnFailureListener(e -> {
                        setLoading(false);
                        Toast.makeText(this, "Failed to schedule: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
        });
    }

    private void showScheduledDialog(String title, String meetingId, String password, String dateTimeText) {
        String passText = password.isEmpty() ? "(No passcode required)" : password;
        String joinLink = MeetingLinkUtils.buildJoinLink(meetingId, password, title);
        String message = "Topic: " + title
                + "\nDate & Time: " + dateTimeText
                + "\nMeeting Code: " + meetingId
                + "\nPasscode: " + passText
                + "\n\nInvite Link:\n" + joinLink
                + "\n\nA reminder will notify you 5 minutes before the meeting.";

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Meeting Scheduled!")
                .setMessage(message)
                .setCancelable(false)
                .setNeutralButton("Copy Link", null)
                .setNegativeButton("Share Link", null)
                .setPositiveButton("Done", (d, which) -> finish())
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                    MeetingLinkUtils.copyScheduledMeetingLink(
                            ScheduleMeetingActivity.this, title, meetingId, password, dateTimeText));
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v ->
                    MeetingLinkUtils.shareScheduledMeetingLink(
                            ScheduleMeetingActivity.this, title, meetingId, password, dateTimeText));
        });
        dialog.show();
    }

    private void setLoading(boolean loading) {
        binding.btnConfirmSchedule.setEnabled(!loading);
        if (binding.progressBar != null) {
            binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
    }

    private void scheduleReminder(String topic, String meetingId, long meetingTimeMs) {
        long reminderTimeMs = meetingTimeMs - (5 * 60 * 1000);
        if (reminderTimeMs <= System.currentTimeMillis()) {
            reminderTimeMs = System.currentTimeMillis() + 3000;
        }

        Intent intent = new Intent(this, MeetingReminderReceiver.class);
        intent.putExtra(MeetingReminderReceiver.EXTRA_TITLE, topic);
        intent.putExtra(MeetingReminderReceiver.EXTRA_MEETING_ID, meetingId);

        int requestCode = (int) (meetingTimeMs % Integer.MAX_VALUE);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                this, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP, reminderTimeMs, pendingIntent);
                    } else {
                        alarmManager.set(AlarmManager.RTC_WAKEUP, reminderTimeMs, pendingIntent);
                    }
                } else {
                    alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, reminderTimeMs, pendingIntent);
                }
            } catch (SecurityException ignored) {
                alarmManager.set(AlarmManager.RTC_WAKEUP, reminderTimeMs, pendingIntent);
            }
        }
    }

    public static void cancelReminder(Context context, long meetingTimeMs) {
        if (context == null || meetingTimeMs <= 0L) return;
        Intent intent = new Intent(context, MeetingReminderReceiver.class);
        int requestCode = (int) (meetingTimeMs % Integer.MAX_VALUE);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
        );
        if (pendingIntent != null) {
            AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager != null) {
                alarmManager.cancel(pendingIntent);
            }
            pendingIntent.cancel();
        }
    }

    private long getMaxScheduleTimeMs() {
        Calendar maxCal = Calendar.getInstance();
        maxCal.add(Calendar.DAY_OF_YEAR, MAX_SCHEDULE_DAYS);
        maxCal.set(Calendar.HOUR_OF_DAY, 23);
        maxCal.set(Calendar.MINUTE, 59);
        maxCal.set(Calendar.SECOND, 59);
        maxCal.set(Calendar.MILLISECOND, 999);
        return maxCal.getTimeInMillis();
    }

    private String getFormattedSelectedDateTime() {
        return DateTimeUtils.getFormattedDate(scheduledCalendar.getTime()) + ", " +
                DateTimeUtils.getFormattedTime(
                        scheduledCalendar.get(Calendar.HOUR_OF_DAY),
                        scheduledCalendar.get(Calendar.MINUTE));
    }

    private void updateDateTimeLabel() {
        binding.tvSelectedDateTime.setText("Selected: " + getFormattedSelectedDateTime());
    }
}

package com.example.zoom_clone.ui.meetings;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.zoom_clone.data.FirebaseManager;
import com.example.zoom_clone.databinding.ActivityNewMeetingBinding;
import com.example.zoom_clone.models.MeetUser;
import com.example.zoom_clone.ui.conference.VideoConferenceActivity;
import com.example.zoom_clone.utils.MeetingLinkUtils;

import java.util.Random;

public class NewMeetingActivity extends AppCompatActivity {

    private ActivityNewMeetingBinding binding;
    private FirebaseManager firebaseManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityNewMeetingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        firebaseManager = FirebaseManager.getInstance();

        binding.btnStartMeeting.setOnClickListener(v -> {
            String title = binding.etMeetingTitle.getText() != null ? binding.etMeetingTitle.getText().toString().trim() : "Instant Meeting";
            String password = binding.etMeetingPassword.getText() != null ? binding.etMeetingPassword.getText().toString().trim() : "";

            MeetUser user = firebaseManager.getCurUser();
            String meetingId;
            if (binding.switchPersonalId.isChecked() && user != null && !user.getMeetingId().isEmpty()) {
                meetingId = user.getMeetingId();
            } else {
                meetingId = String.format("%010d", Math.abs(new Random().nextLong() % 10000000000L));
            }

            binding.btnStartMeeting.setEnabled(false);
            if (binding.progressBar != null) {
                binding.progressBar.setVisibility(View.VISIBLE);
            }

            final String finalTitle = title.isEmpty() ? "Instant Meeting" : title;
            try {
                firebaseManager.createMeeting(meetingId, finalTitle, password)
                        .addOnSuccessListener(ref -> showMeetingInfoDialog(finalTitle, meetingId, password))
                        .addOnFailureListener(e -> showMeetingInfoDialog(finalTitle, meetingId, password));
            } catch (Exception e) {
                showMeetingInfoDialog(finalTitle, meetingId, password);
            }
        });
    }

    private void showMeetingInfoDialog(String title, String meetingId, String password) {
        if (binding.progressBar != null) {
            binding.progressBar.setVisibility(View.GONE);
        }
        binding.btnStartMeeting.setEnabled(true);

        String passText = password.isEmpty() ? "(No password required)" : password;
        String joinLink = MeetingLinkUtils.buildJoinLink(meetingId, password, title);
        String dialogMessage = "Topic: " + title
                + "\nMeeting ID: " + meetingId
                + "\nPassword: " + passText
                + "\n\nInvite Link:\n" + joinLink;

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Meeting Created")
                .setMessage(dialogMessage)
                .setCancelable(false)
                .setNeutralButton("Copy Link", null)
                .setNegativeButton("Share Link", null)
                .setPositiveButton("Start Now", (d, which) -> launchConference(title, meetingId, password))
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                    MeetingLinkUtils.copyMeetingLink(NewMeetingActivity.this, title, meetingId, password));
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v ->
                    MeetingLinkUtils.shareMeetingLink(NewMeetingActivity.this, title, meetingId, password));
        });
        dialog.show();
    }

    private void launchConference(String title, String meetingId, String password) {
        MeetUser currentUser = firebaseManager.getCurUser();
        String userId = currentUser != null && !currentUser.getId().isEmpty() ? currentUser.getId() : "user_" + System.currentTimeMillis();
        String userName = currentUser != null && !currentUser.getName().isEmpty() ? currentUser.getName() : "Host";

        Intent intent = new Intent(NewMeetingActivity.this, VideoConferenceActivity.class);
        intent.putExtra("conferenceID", meetingId);
        intent.putExtra("userID", userId);
        intent.putExtra("userName", userName);
        intent.putExtra("meetingTitle", title);
        intent.putExtra("meetingPassword", password);
        intent.putExtra("isVideoOn", binding.switchVideo.isChecked());
        intent.putExtra("isAudioOn", binding.switchAudio.isChecked());
        startActivity(intent);
        finish();
    }
}

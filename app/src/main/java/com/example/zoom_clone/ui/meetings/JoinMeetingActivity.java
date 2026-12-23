package com.example.zoom_clone.ui.meetings;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.zoom_clone.data.FirebaseManager;
import com.example.zoom_clone.databinding.ActivityJoinMeetingBinding;
import com.example.zoom_clone.models.MeetUser;
import com.example.zoom_clone.models.Meeting;
import com.example.zoom_clone.ui.conference.VideoConferenceActivity;
import com.example.zoom_clone.utils.MeetingLinkUtils;

public class JoinMeetingActivity extends AppCompatActivity {

    private ActivityJoinMeetingBinding binding;
    private FirebaseManager firebaseManager;
    private String pendingMeetingTitle = "";
    private boolean isApplyingLink = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityJoinMeetingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        firebaseManager = FirebaseManager.getInstance();

        prefillUserName();
        handleIncomingLink(getIntent());

        // Auto-extract Meeting ID and Password when a link or full invite message is pasted
        binding.etMeetingId.addTextChangedListener(new TextWatcher() {
            private boolean wasPaste = false;
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                wasPaste = (count > 1);
            }
            @Override
            public void afterTextChanged(Editable s) {
                if (isApplyingLink || !wasPaste || s == null) return;
                Uri uri = MeetingLinkUtils.parseLinkUri(s.toString());
                if (uri != null && extractMeetingId(uri) != null) {
                    applyLinkUri(uri);
                    Toast.makeText(JoinMeetingActivity.this, "Meeting link detected! ID & password filled.", Toast.LENGTH_SHORT).show();
                }
            }
        });

        binding.btnConfirmJoin.setOnClickListener(v -> {
            String rawId = binding.etMeetingId.getText() != null ? binding.etMeetingId.getText().toString().trim() : "";
            String joinName = binding.etJoinName.getText() != null ? binding.etJoinName.getText().toString().trim() : "";
            String password = binding.etJoinPassword.getText() != null ? binding.etJoinPassword.getText().toString().trim() : "";

            // Support pasting or typing a full invite link (or full copied message) into the Meeting ID field
            Uri pastedUri = MeetingLinkUtils.parseLinkUri(rawId);
            if (pastedUri != null) {
                if (extractMeetingId(pastedUri) == null) {
                    Toast.makeText(this, "Invalid meeting link. Missing meeting ID.", Toast.LENGTH_SHORT).show();
                    return;
                }
                applyLinkUri(pastedUri);
                rawId = binding.etMeetingId.getText() != null ? binding.etMeetingId.getText().toString().trim() : "";
                password = binding.etJoinPassword.getText() != null ? binding.etJoinPassword.getText().toString().trim() : "";
            }

            if (rawId.isEmpty()) {
                Toast.makeText(this, "Please enter a Meeting ID or invite link", Toast.LENGTH_SHORT).show();
                return;
            }

            if (joinName.isEmpty()) {
                joinName = "Guest";
            }

            final String meetingId = rawId;
            final String finalPassword = password;
            final String finalJoinName = joinName;

            setLoading(true);

            try {
                firebaseManager.findHostByMeetingId(meetingId).addOnCompleteListener(task -> {
                    MeetUser host = (task.isSuccessful()) ? task.getResult() : null;
                    if (host == null) {
                        // Room may use a random (non-PMI) ID — proceed to join with entered details
                        saveJoinedAndLaunch(meetingId, finalJoinName, finalPassword,
                                pendingMeetingTitle.isEmpty() ? "Meeting " + meetingId : pendingMeetingTitle,
                                "Host", "");
                        return;
                    }

                    firebaseManager.fetchLatestMeetingByHostAndId(host.getId(), meetingId)
                            .addOnCompleteListener(mTask -> {
                                Meeting latest = mTask.isSuccessful() ? mTask.getResult() : null;
                                if (latest != null && !latest.getPassword().isEmpty()
                                        && !latest.getPassword().equals(finalPassword)) {
                                    setLoading(false);
                                    Toast.makeText(this, "Incorrect meeting password. Please try again.", Toast.LENGTH_LONG).show();
                                    return;
                                }

                                String resolvedTitle = !pendingMeetingTitle.isEmpty()
                                        ? pendingMeetingTitle
                                        : (latest != null && !latest.getName().isEmpty()
                                                ? latest.getName()
                                                : "Meeting with " + host.getName());
                                saveJoinedAndLaunch(meetingId, finalJoinName, finalPassword,
                                        resolvedTitle, host.getName(), host.getEmail());
                            });
                });
            } catch (Exception e) {
                saveJoinedAndLaunch(meetingId, finalJoinName, finalPassword,
                        pendingMeetingTitle.isEmpty() ? "Meeting " + meetingId : pendingMeetingTitle,
                        "Host", "");
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingLink(intent);
    }

    private void prefillUserName() {
        MeetUser currentUser = firebaseManager.getCurUser();
        if (currentUser != null && !currentUser.getName().isEmpty()) {
            binding.etJoinName.setText(currentUser.getName());
        } else if (firebaseManager.isLoggedIn()) {
            firebaseManager.fetchSelfData().addOnSuccessListener(user -> {
                if (user != null && binding.etJoinName.getText() != null
                        && binding.etJoinName.getText().toString().trim().isEmpty()) {
                    binding.etJoinName.setText(user.getName());
                }
            });
        }
    }

    private void handleIncomingLink(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        applyLinkUri(intent.getData());
        Toast.makeText(this, "Meeting link loaded! Tap Join Meeting.", Toast.LENGTH_SHORT).show();
    }

    private String extractMeetingId(Uri uri) {
        String id = uri.getQueryParameter(MeetingLinkUtils.PARAM_ID);
        if (id == null || id.trim().isEmpty()) id = uri.getQueryParameter("meetingId");
        if (id == null || id.trim().isEmpty()) id = uri.getQueryParameter("conferenceID");
        return (id != null && !id.trim().isEmpty()) ? id.trim() : null;
    }

    private void applyLinkUri(Uri uri) {
        String id = extractMeetingId(uri);

        String pwd = uri.getQueryParameter(MeetingLinkUtils.PARAM_PASSWORD);
        if (pwd == null) pwd = uri.getQueryParameter("password");

        String title = uri.getQueryParameter(MeetingLinkUtils.PARAM_TITLE);
        if (title != null && !title.trim().isEmpty()) {
            pendingMeetingTitle = title.trim();
        }

        isApplyingLink = true;
        try {
            if (id != null) {
                binding.etMeetingId.setText(id);
                binding.etMeetingId.setSelection(id.length());
            }
            if (pwd != null && !pwd.trim().isEmpty()) {
                binding.etJoinPassword.setText(pwd.trim());
            }
        } finally {
            isApplyingLink = false;
        }
    }

    private void saveJoinedAndLaunch(String meetingId, String joinName, String password,
                                     String title, String hostName, String hostEmail) {
        try {
            if (firebaseManager.isLoggedIn()) {
                Meeting joinedRecord = new Meeting(
                        title,
                        meetingId,
                        hostName,
                        hostEmail,
                        String.valueOf(System.currentTimeMillis()),
                        password
                );
                firebaseManager.saveJoinedMeeting(joinedRecord);
            }
        } catch (Exception ignored) {}

        setLoading(false);
        launchConference(meetingId, joinName, title, password);
    }

    private void setLoading(boolean loading) {
        binding.btnConfirmJoin.setEnabled(!loading);
        if (binding.progressBar != null) {
            binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
    }

    private void launchConference(String meetingId, String joinName, String title, String password) {
        MeetUser user = firebaseManager.getCurUser();
        String userId = user != null && !user.getId().isEmpty() ? user.getId() : "user_" + System.currentTimeMillis();

        Intent intent = new Intent(JoinMeetingActivity.this, VideoConferenceActivity.class);
        intent.putExtra("conferenceID", meetingId);
        intent.putExtra("userID", userId);
        intent.putExtra("userName", joinName);
        intent.putExtra("meetingTitle", title);
        intent.putExtra("meetingPassword", password);
        intent.putExtra("isVideoOn", binding.switchJoinVideo.isChecked());
        intent.putExtra("isAudioOn", binding.switchJoinAudio.isChecked());
        startActivity(intent);
        finish();
    }
}

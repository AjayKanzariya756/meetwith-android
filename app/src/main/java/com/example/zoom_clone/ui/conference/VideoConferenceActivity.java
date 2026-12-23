package com.example.zoom_clone.ui.conference;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.zoom_clone.R;
import com.example.zoom_clone.utils.MeetingLinkUtils;
import com.example.zoom_clone.utils.Secrets;
import com.zegocloud.uikit.components.common.ZegoPresetResolution;
import com.zegocloud.uikit.prebuilt.videoconference.ZegoUIKitPrebuiltVideoConferenceConfig;
import com.zegocloud.uikit.prebuilt.videoconference.ZegoUIKitPrebuiltVideoConferenceFragment;
import com.zegocloud.uikit.prebuilt.videoconference.config.ZegoMenuBarButtonName;
import com.zegocloud.uikit.prebuilt.videoconference.config.ZegoPrebuiltVideoConfig;
import com.zegocloud.uikit.service.defines.ZegoScenario;

import im.zego.zegoexpress.ZegoExpressEngine;
import im.zego.zegoexpress.entity.ZegoEngineConfig;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class VideoConferenceActivity extends AppCompatActivity {

    private String conferenceID;
    private String userID;
    private String userName;
    private String meetingTitle;
    private String meetingPassword;
    private boolean isVideoOn;
    private boolean isAudioOn;
    private ImageButton btnShareMeetingLink;

    private final ActivityResultLauncher<String[]> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean cameraGranted = result.get(Manifest.permission.CAMERA);
                Boolean audioGranted = result.get(Manifest.permission.RECORD_AUDIO);

                boolean coreGranted = Boolean.TRUE.equals(cameraGranted) && Boolean.TRUE.equals(audioGranted);

                if (coreGranted) {
                    addConferenceFragment();
                } else {
                    Toast.makeText(this, "Camera and Microphone permissions are required to join the meeting.", Toast.LENGTH_LONG).show();
                    finish();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_video_conference);

        conferenceID = getIntent().getStringExtra("conferenceID");
        userID = getIntent().getStringExtra("userID");
        userName = getIntent().getStringExtra("userName");
        meetingTitle = getIntent().getStringExtra("meetingTitle");
        meetingPassword = getIntent().getStringExtra("meetingPassword");
        isVideoOn = getIntent().getBooleanExtra("isVideoOn", true);
        isAudioOn = getIntent().getBooleanExtra("isAudioOn", true);

        if (meetingTitle == null || meetingTitle.trim().isEmpty()) {
            meetingTitle = "MeetWith Meeting";
        }
        if (meetingPassword == null) {
            meetingPassword = "";
        }

        if (conferenceID != null) {
            conferenceID = conferenceID.replaceAll("[^a-zA-Z0-9_]", "");
        }
        if (userID != null) {
            userID = userID.replaceAll("[^a-zA-Z0-9_]", "");
        }

        if (conferenceID == null || conferenceID.trim().isEmpty()) {
            conferenceID = "room_" + System.currentTimeMillis();
        }
        if (userID == null || userID.trim().isEmpty()) {
            userID = "user_" + System.currentTimeMillis();
        }
        if (userName == null || userName.trim().isEmpty()) {
            userName = "Guest";
        }

        btnShareMeetingLink = findViewById(R.id.btnShareMeetingLink);
        if (btnShareMeetingLink != null) {
            btnShareMeetingLink.bringToFront();
            btnShareMeetingLink.setOnClickListener(v -> showShareMeetingDialog());
        }

        if (checkPermissions()) {
            addConferenceFragment();
        } else {
            requestRequiredPermissions();
        }
    }

    private void showShareMeetingDialog() {
        String passText = meetingPassword.isEmpty() ? "(No password required)" : meetingPassword;
        String joinLink = MeetingLinkUtils.buildJoinLink(conferenceID, meetingPassword, meetingTitle);
        String message = "Topic: " + meetingTitle
                + "\nMeeting ID: " + conferenceID
                + "\nPassword: " + passText
                + "\n\nInvite Link:\n" + joinLink;

        new AlertDialog.Builder(this)
                .setTitle("Share Meeting Link")
                .setMessage(message)
                .setPositiveButton("Share Link", (dialog, which) ->
                        MeetingLinkUtils.shareMeetingLink(this, meetingTitle, conferenceID, meetingPassword))
                .setNeutralButton("Copy Link", (dialog, which) ->
                        MeetingLinkUtils.copyMeetingLink(this, meetingTitle, conferenceID, meetingPassword))
                .setNegativeButton("Close", null)
                .show();
    }

    private boolean checkPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
               ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestRequiredPermissions() {
        requestPermissionLauncher.launch(getRequiredPermissions());
    }

    private String[] getRequiredPermissions() {
        List<String> list = new ArrayList<>();
        list.add(Manifest.permission.CAMERA);
        list.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        return list.toArray(new String[0]);
    }

    private void addConferenceFragment() {
        long appID = Secrets.APP_ID;
        String appSign = Secrets.APP_SIGN;

        Log.d("VideoConference", "addConferenceFragment: appID=" + appID + ", conferenceID=" + conferenceID + ", userID=" + userID + ", userName=" + userName);

        try {
            ZegoUIKitPrebuiltVideoConferenceConfig config = new ZegoUIKitPrebuiltVideoConferenceConfig();
            config.turnOnCameraWhenJoining = isVideoOn;
            config.turnOnMicrophoneWhenJoining = isAudioOn;
            config.useSpeakerWhenJoining = true;

            // Android emulators (especially Android 13+) often fail with hardware MediaCodec
            // encoding/decoding, showing black/blank video or missing streams.
            // Force software codecs and lower resolution for smooth emulator playback;
            // real physical devices continue using full hardware acceleration.
            if (isEmulator()) {
                Log.d("VideoConference", "Emulator detected: setting static software codec config");
                config.videoConfig = new ZegoPrebuiltVideoConfig(ZegoPresetResolution.PRESET_360P);

                ZegoEngineConfig engineConfig = new ZegoEngineConfig();
                engineConfig.advancedConfig.put("enable_hardware_encode", "false");
                engineConfig.advancedConfig.put("enable_hardware_decode", "false");
                engineConfig.advancedConfig.put("camera_type", "2");
                ZegoExpressEngine.setEngineConfig(engineConfig);
            }

            // Bottom menu bar: keep visible with Camera, Mic, Switch Camera, Speaker, Chat & Leave
            config.bottomMenuBarConfig.buttons = new ArrayList<>(Arrays.asList(
                    ZegoMenuBarButtonName.TOGGLE_CAMERA_BUTTON,
                    ZegoMenuBarButtonName.TOGGLE_MICROPHONE_BUTTON,
                    ZegoMenuBarButtonName.SWITCH_CAMERA_BUTTON,
                    ZegoMenuBarButtonName.SWITCH_AUDIO_OUTPUT_BUTTON,
                    ZegoMenuBarButtonName.CHAT_BUTTON,
                    ZegoMenuBarButtonName.LEAVE_BUTTON
            ));
            config.bottomMenuBarConfig.maxCount = 6;
            config.bottomMenuBarConfig.hideAutomatically = false;

            // Ensure sound wave indicator shows when mic is picking up audio
            config.audioVideoViewConfig.showSoundWavesInAudioMode = true;
            config.audioVideoViewConfig.showMicrophoneStateOnView = true;
            config.audioVideoViewConfig.showCameraStateOnView = true;

            ZegoUIKitPrebuiltVideoConferenceFragment fragment = ZegoUIKitPrebuiltVideoConferenceFragment.newInstance(
                    appID, appSign, userID, userName, conferenceID, config);

            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragment_container, fragment)
                    .commitAllowingStateLoss();

            // Additional safety fallback: enforce software encoding if engine initializes after fragment attach
            if (isEmulator()) {
                getWindow().getDecorView().postDelayed(() -> {
                    ZegoExpressEngine engine = ZegoExpressEngine.getEngine();
                    if (engine != null) {
                        Log.d("VideoConference", "Post-attach emulator setup: disabling hardware encoder/decoder and starting preview");
                        engine.enableHardwareEncoder(false);
                        engine.enableHardwareDecoder(false);
                        engine.enableCamera(true);
                        engine.startPreview();
                    }
                }, 1000);
            }
        } catch (Exception e) {
            Log.e("VideoConference", "Error embedding ZegoUIKit fragment: " + e.getMessage(), e);
            Toast.makeText(this, "Error starting conference: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean isEmulator() {
        return (Build.FINGERPRINT != null && (Build.FINGERPRINT.startsWith("generic")
                || Build.FINGERPRINT.startsWith("unknown")
                || Build.FINGERPRINT.contains("emu")
                || Build.FINGERPRINT.contains("google_sdk")))
                || (Build.MODEL != null && (Build.MODEL.contains("google_sdk")
                || Build.MODEL.contains("Emulator")
                || Build.MODEL.contains("Android SDK built for x86")
                || Build.MODEL.contains("sdk_gphone")
                || Build.MODEL.contains("gphone")))
                || (Build.HARDWARE != null && (Build.HARDWARE.contains("goldfish")
                || Build.HARDWARE.contains("ranchu")
                || Build.HARDWARE.contains("vbox86")))
                || (Build.PRODUCT != null && (Build.PRODUCT.contains("sdk_gphone")
                || Build.PRODUCT.contains("emulator")
                || Build.PRODUCT.contains("simulator")
                || Build.PRODUCT.contains("vbox86p")))
                || (Build.MANUFACTURER != null && Build.MANUFACTURER.contains("Genymotion"))
                || (Build.BRAND != null && Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"));
    }
}
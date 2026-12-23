package com.example.zoom_clone.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MeetingLinkUtils {

    public static final String SCHEME = "meetwith";
    public static final String HOST = "join";
    public static final String PARAM_ID = "id";
    public static final String PARAM_PASSWORD = "pwd";
    public static final String PARAM_TITLE = "title";
    private static final Pattern LINK_PATTERN =
            Pattern.compile("(meetwith://join\\S+|https?://\\S+/join\\S*)", Pattern.CASE_INSENSITIVE);

    public static String buildJoinLink(String meetingId, String password, String title) {
        String safeId = meetingId != null ? meetingId.trim() : "";
        Uri.Builder builder = new Uri.Builder()
                .scheme(SCHEME)
                .authority(HOST)
                .appendQueryParameter(PARAM_ID, safeId);

        if (password != null && !password.trim().isEmpty()) {
            builder.appendQueryParameter(PARAM_PASSWORD, password.trim());
        }
        if (title != null && !title.trim().isEmpty()) {
            builder.appendQueryParameter(PARAM_TITLE, title.trim());
        }
        return builder.build().toString();
    }

    public static String buildShareMessage(String title, String meetingId, String password) {
        return buildScheduledShareMessage(title, meetingId, password, null);
    }

    public static String buildScheduledShareMessage(String title, String meetingId, String password, String dateTimeText) {
        String safeTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : "MeetWith Meeting";
        String safeId = meetingId != null ? meetingId.trim() : "";
        String safePass = (password != null && !password.trim().isEmpty()) ? password.trim() : "None";
        String link = buildJoinLink(safeId, password, safeTitle);

        StringBuilder sb = new StringBuilder();
        sb.append("Join my meeting on MeetWith!\n\n");
        sb.append("Topic: ").append(safeTitle).append("\n");
        if (dateTimeText != null && !dateTimeText.trim().isEmpty()) {
            sb.append("Date & Time: ").append(dateTimeText.trim()).append("\n");
        }
        sb.append("Meeting Code: ").append(safeId).append("\n");
        sb.append("Passcode: ").append(safePass).append("\n");
        sb.append("Join Link: ").append(link);
        return sb.toString();
    }

    public static void shareMeetingLink(Context context, String title, String meetingId, String password) {
        shareScheduledMeetingLink(context, title, meetingId, password, null);
    }

    public static void shareScheduledMeetingLink(Context context, String title, String meetingId, String password, String dateTimeText) {
        String message = buildScheduledShareMessage(title, meetingId, password, dateTimeText);
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, "Join my MeetWith meeting");
        shareIntent.putExtra(Intent.EXTRA_TEXT, message);
        context.startActivity(Intent.createChooser(shareIntent, "Share Meeting Link & Code"));
    }

    public static void copyMeetingLink(Context context, String title, String meetingId, String password) {
        copyScheduledMeetingLink(context, title, meetingId, password, null);
    }

    public static void copyScheduledMeetingLink(Context context, String title, String meetingId, String password, String dateTimeText) {
        String message = buildScheduledShareMessage(title, meetingId, password, dateTimeText);
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            ClipData clip = ClipData.newPlainText("MeetWith Meeting Invite", message);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(context, "Meeting link & code copied!", Toast.LENGTH_SHORT).show();
        }
    }

    public static void copyMeetingCode(Context context, String meetingId) {
        String safeId = meetingId != null ? meetingId.trim() : "";
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            ClipData clip = ClipData.newPlainText("MeetWith Meeting Code", safeId);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(context, "Meeting code copied: " + safeId, Toast.LENGTH_SHORT).show();
        }
    }

    public static Uri parseLinkUri(String input) {
        if (input == null) return null;
        String trimmed = input.trim();
        if (trimmed.isEmpty()) return null;

        Matcher matcher = LINK_PATTERN.matcher(trimmed);
        if (matcher.find()) {
            return Uri.parse(matcher.group(1));
        }

        if (trimmed.startsWith(SCHEME + "://") || trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            return Uri.parse(trimmed);
        }
        return null;
    }
}

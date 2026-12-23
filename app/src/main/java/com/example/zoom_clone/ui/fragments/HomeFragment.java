package com.example.zoom_clone.ui.fragments;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.example.zoom_clone.R;
import com.example.zoom_clone.adapters.MeetingAdapter;
import com.example.zoom_clone.data.FirebaseManager;
import com.example.zoom_clone.databinding.FragmentHomeBinding;
import com.example.zoom_clone.models.MeetUser;
import com.example.zoom_clone.models.Meeting;
import com.example.zoom_clone.ui.conference.VideoConferenceActivity;
import com.example.zoom_clone.ui.meetings.JoinMeetingActivity;
import com.example.zoom_clone.ui.meetings.NewMeetingActivity;
import com.example.zoom_clone.ui.meetings.ScheduleMeetingActivity;
import com.example.zoom_clone.utils.MeetingLinkUtils;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private FirebaseManager firebaseManager;
    private MeetingAdapter upcomingAdapter;
    private MeetingAdapter recentAdapter;
    private boolean selectingUpcoming = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        firebaseManager = FirebaseManager.getInstance();

        upcomingAdapter = new MeetingAdapter(createListener(true));
        binding.rvUpcomingMeetings.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvUpcomingMeetings.setAdapter(upcomingAdapter);

        recentAdapter = new MeetingAdapter(createListener(false));
        binding.rvRecentMeetings.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvRecentMeetings.setAdapter(recentAdapter);

        binding.btnHomeSelectAll.setOnClickListener(v -> {
            if (selectingUpcoming) {
                upcomingAdapter.selectAll();
            } else {
                recentAdapter.selectAll();
            }
        });
        binding.btnHomeCancelSelection.setOnClickListener(v -> {
            upcomingAdapter.clearSelection();
            recentAdapter.clearSelection();
        });
        binding.btnHomeDeleteSelected.setOnClickListener(v -> confirmDeleteMultiple());

        loadUserData();
        loadMeetings();

        // 4 Quick Actions
        binding.btnActionNewMeeting.setOnClickListener(v ->
                startActivity(new Intent(getActivity(), NewMeetingActivity.class)));

        binding.btnActionJoin.setOnClickListener(v ->
                startActivity(new Intent(getActivity(), JoinMeetingActivity.class)));

        binding.btnActionSchedule.setOnClickListener(v ->
                startActivity(new Intent(getActivity(), ScheduleMeetingActivity.class)));

        binding.btnActionShare.setOnClickListener(v -> {
            MeetUser user = firebaseManager.getCurUser();
            if (user != null) {
                MeetingLinkUtils.shareMeetingLink(
                        requireContext(),
                        user.getName() + "'s Personal Room",
                        user.getMeetingId(),
                        ""
                );
            }
        });
    }

    private MeetingAdapter.OnMeetingClickListener createListener(boolean isUpcomingList) {
        return new MeetingAdapter.OnMeetingClickListener() {
            @Override
            public void onJoinClick(Meeting meeting) {
                launchMeeting(meeting);
            }

            @Override
            public void onDeleteClick(Meeting meeting, boolean isUpcoming) {
                confirmDeleteSingle(meeting, isUpcoming);
            }

            @Override
            public void onSelectionChanged(int selectedCount, boolean inSelectionMode) {
                if (!isAdded()) return;
                if (inSelectionMode) {
                    selectingUpcoming = isUpcomingList;
                    if (isUpcomingList && recentAdapter.isSelectionMode()) {
                        recentAdapter.clearSelection();
                    } else if (!isUpcomingList && upcomingAdapter.isSelectionMode()) {
                        upcomingAdapter.clearSelection();
                    }
                    binding.homeSelectionBar.setVisibility(View.VISIBLE);
                    binding.tvHomeSelectedCount.setText(selectedCount + " selected");
                    binding.btnHomeDeleteSelected.setText(isUpcomingList ? "Cancel" : "Delete");
                } else if (!upcomingAdapter.isSelectionMode() && !recentAdapter.isSelectionMode()) {
                    binding.homeSelectionBar.setVisibility(View.GONE);
                }
            }
        };
    }

    @Override
    public void onResume() {
        super.onResume();
        if (firebaseManager != null) {
            loadUserData();
            loadMeetings();
        }
    }

    private void loadUserData() {
        MeetUser user = firebaseManager.getCurUser();
        if (user != null) {
            binding.tvGreeting.setText("Hello, " + user.getName() + "!");
            binding.tvUserMeetingId.setText("Personal ID: " + user.getMeetingId());
            final String meetId = user.getMeetingId();
            binding.btnCopyMeetingId.setOnClickListener(cv -> {
                ClipboardManager clipboard = (ClipboardManager) requireContext()
                        .getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("Meeting ID", meetId);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(clip);
                    Toast.makeText(getContext(), "Meeting ID copied!", Toast.LENGTH_SHORT).show();
                }
            });
            if (user.getImage() != null && !user.getImage().isEmpty()) {
                Glide.with(this)
                        .load(user.getImage())
                        .placeholder(R.drawable.student)
                        .error(R.drawable.student)
                        .into(binding.ivHeaderAvatar);
            }
        } else {
            firebaseManager.fetchSelfData().addOnSuccessListener(u -> {
                if (u != null && isAdded()) {
                    loadUserData();
                    loadMeetings();
                }
            });
        }
    }

    private void loadMeetings() {
        if (firebaseManager.getCreatedMeetingsQuery() == null) return;
        firebaseManager.getCreatedMeetingsQuery().get().addOnSuccessListener(snapshots -> {
            if (!isAdded()) return;
            long now = System.currentTimeMillis();
            List<Meeting> upcoming = new ArrayList<>();
            List<Meeting> recent = new ArrayList<>();

            for (QueryDocumentSnapshot doc : snapshots) {
                Meeting m = doc.toObject(Meeting.class);
                m.setDocId(doc.getId());
                long ts = MeetingAdapter.parseTimestamp(m.getDate());
                if (ts > now) {
                    upcoming.add(m);
                } else {
                    recent.add(m);
                }
            }

            // Soonest upcoming meetings first
            Collections.sort(upcoming, (a, b) ->
                    Long.compare(MeetingAdapter.parseTimestamp(a.getDate()), MeetingAdapter.parseTimestamp(b.getDate())));

            // Most recent past meetings first (capped at 5)
            Collections.sort(recent, (a, b) ->
                    Long.compare(MeetingAdapter.parseTimestamp(b.getDate()), MeetingAdapter.parseTimestamp(a.getDate())));
            if (recent.size() > 5) {
                recent = new ArrayList<>(recent.subList(0, 5));
            }

            upcomingAdapter.setMeetings(upcoming);
            binding.tvNoUpcomingMeetings.setVisibility(upcoming.isEmpty() ? View.VISIBLE : View.GONE);

            recentAdapter.setMeetings(recent);
            binding.tvNoRecentMeetings.setVisibility(recent.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private void confirmDeleteSingle(Meeting meeting, boolean isUpcoming) {
        if (meeting.getDocId().isEmpty()) {
            Toast.makeText(getContext(), "Unable to delete this record.", Toast.LENGTH_SHORT).show();
            return;
        }
        String title = isUpcoming ? "Cancel Scheduled Meeting" : "Delete Meeting";
        String msg = isUpcoming
                ? "Cancel \"" + meeting.getName() + "\" and remove its reminder?"
                : "Delete \"" + meeting.getName() + "\" from recent meetings?";
        String positive = isUpcoming ? "Cancel Meeting" : "Delete";

        new AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton(positive, (dialog, which) ->
                        firebaseManager.deleteCreatedMeeting(meeting.getDocId())
                                .addOnSuccessListener(v -> {
                                    if (isUpcoming) {
                                        ScheduleMeetingActivity.cancelReminder(
                                                getContext(), MeetingAdapter.parseTimestamp(meeting.getDate()));
                                    }
                                    if (isAdded()) {
                                        Toast.makeText(getContext(),
                                                isUpcoming ? "Scheduled meeting cancelled." : "Meeting deleted.",
                                                Toast.LENGTH_SHORT).show();
                                        loadMeetings();
                                    }
                                })
                                .addOnFailureListener(e -> {
                                    if (isAdded()) {
                                        Toast.makeText(getContext(), "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                    }
                                }))
                .setNegativeButton("Keep", null)
                .show();
    }

    private void confirmDeleteMultiple() {
        MeetingAdapter activeAdapter = selectingUpcoming ? upcomingAdapter : recentAdapter;
        List<Meeting> selected = activeAdapter.getSelectedMeetings();
        if (selected.isEmpty()) return;

        String actionWord = selectingUpcoming ? "Cancel" : "Delete";
        new AlertDialog.Builder(requireContext())
                .setTitle(actionWord + " Selected Meetings")
                .setMessage(actionWord + " " + selected.size() + " selected meeting"
                        + (selected.size() > 1 ? "s" : "") + "?")
                .setPositiveButton(actionWord, (dialog, which) -> {
                    List<String> docIds = new ArrayList<>();
                    for (Meeting m : selected) {
                        if (!m.getDocId().isEmpty()) {
                            docIds.add(m.getDocId());
                        }
                    }
                    if (docIds.isEmpty()) {
                        activeAdapter.clearSelection();
                        return;
                    }
                    firebaseManager.deleteCreatedMeetingsBatch(docIds)
                            .addOnSuccessListener(v -> {
                                if (selectingUpcoming) {
                                    for (Meeting m : selected) {
                                        ScheduleMeetingActivity.cancelReminder(
                                                getContext(), MeetingAdapter.parseTimestamp(m.getDate()));
                                    }
                                }
                                if (isAdded()) {
                                    Toast.makeText(getContext(),
                                            docIds.size() + " meeting(s) " + (selectingUpcoming ? "cancelled." : "deleted."),
                                            Toast.LENGTH_SHORT).show();
                                    activeAdapter.clearSelection();
                                    loadMeetings();
                                }
                            })
                            .addOnFailureListener(e -> {
                                if (isAdded()) {
                                    Toast.makeText(getContext(), "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton("Keep", null)
                .show();
    }

    private void launchMeeting(Meeting meeting) {
        MeetUser user = firebaseManager.getCurUser();
        String userId = user != null ? user.getId() : "user_" + System.currentTimeMillis();
        String userName = user != null ? user.getName() : "Guest";

        Intent intent = new Intent(getActivity(), VideoConferenceActivity.class);
        intent.putExtra("conferenceID", meeting.getMeetingId());
        intent.putExtra("userID", userId);
        intent.putExtra("userName", userName);
        intent.putExtra("meetingTitle", meeting.getName());
        intent.putExtra("meetingPassword", meeting.getPassword());
        startActivity(intent);
    }
}

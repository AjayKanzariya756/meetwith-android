package com.example.zoom_clone.ui.fragments;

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

import com.example.zoom_clone.adapters.MeetingAdapter;
import com.example.zoom_clone.data.FirebaseManager;
import com.example.zoom_clone.databinding.FragmentHistoryBinding;
import com.example.zoom_clone.models.MeetUser;
import com.example.zoom_clone.models.Meeting;
import com.example.zoom_clone.ui.conference.VideoConferenceActivity;
import com.example.zoom_clone.ui.meetings.ScheduleMeetingActivity;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class HistoryFragment extends Fragment implements MeetingAdapter.OnMeetingClickListener {

    private static final int TAB_CREATED = 0;
    private static final int TAB_SCHEDULED = 1;
    private static final int TAB_JOINED = 2;

    private FragmentHistoryBinding binding;
    private FirebaseManager firebaseManager;
    private MeetingAdapter adapter;
    private int currentTab = TAB_CREATED;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        firebaseManager = FirebaseManager.getInstance();
        adapter = new MeetingAdapter(this);
        binding.rvHistory.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvHistory.setAdapter(adapter);

        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                adapter.clearSelection();
                loadHistory();
            }

            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        binding.swipeRefresh.setOnRefreshListener(this::loadHistory);

        binding.btnSelectAll.setOnClickListener(v -> adapter.selectAll());
        binding.btnCancelSelection.setOnClickListener(v -> adapter.clearSelection());
        binding.btnDeleteSelected.setOnClickListener(v -> confirmDeleteMultiple());

        loadHistory();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (firebaseManager != null) {
            loadHistory();
        }
    }

    private void loadHistory() {
        binding.swipeRefresh.setRefreshing(true);
        Query query = (currentTab == TAB_JOINED)
                ? firebaseManager.getJoinedMeetingsQuery()
                : firebaseManager.getCreatedMeetingsQuery();
        if (query == null) {
            binding.swipeRefresh.setRefreshing(false);
            return;
        }

        query.get().addOnSuccessListener(snapshots -> {
            if (!isAdded()) return;
            binding.swipeRefresh.setRefreshing(false);
            long now = System.currentTimeMillis();
            List<Meeting> meetings = new ArrayList<>();
            for (QueryDocumentSnapshot doc : snapshots) {
                Meeting m = doc.toObject(Meeting.class);
                m.setDocId(doc.getId());
                if (currentTab == TAB_SCHEDULED) {
                    if (MeetingAdapter.parseTimestamp(m.getDate()) > now) {
                        meetings.add(m);
                    }
                } else {
                    meetings.add(m);
                }
            }

            if (currentTab == TAB_SCHEDULED) {
                Collections.sort(meetings, (a, b) ->
                        Long.compare(MeetingAdapter.parseTimestamp(a.getDate()), MeetingAdapter.parseTimestamp(b.getDate())));
            } else {
                Collections.sort(meetings, (a, b) ->
                        Long.compare(MeetingAdapter.parseTimestamp(b.getDate()), MeetingAdapter.parseTimestamp(a.getDate())));
            }

            adapter.setMeetings(meetings);
            if (meetings.isEmpty()) {
                binding.tvNoHistory.setText(currentTab == TAB_SCHEDULED
                        ? "No upcoming scheduled meetings."
                        : "No meeting history yet.");
                binding.tvNoHistory.setVisibility(View.VISIBLE);
            } else {
                binding.tvNoHistory.setVisibility(View.GONE);
            }
        }).addOnFailureListener(e -> {
            if (!isAdded()) return;
            binding.swipeRefresh.setRefreshing(false);
        });
    }

    @Override
    public void onJoinClick(Meeting meeting) {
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

    @Override
    public void onDeleteClick(Meeting meeting, boolean isUpcoming) {
        if (meeting.getDocId().isEmpty()) {
            Toast.makeText(getContext(), "Unable to delete this record.", Toast.LENGTH_SHORT).show();
            return;
        }
        String title = isUpcoming ? "Cancel Scheduled Meeting" : "Delete Meeting";
        String msg = isUpcoming
                ? "Cancel \"" + meeting.getName() + "\" and remove its reminder?"
                : "Delete \"" + meeting.getName() + "\" from your history?";
        String positive = isUpcoming ? "Cancel Meeting" : "Delete";

        new AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton(positive, (dialog, which) -> {
                    boolean joined = (currentTab == TAB_JOINED);
                    (joined ? firebaseManager.deleteJoinedMeeting(meeting.getDocId())
                            : firebaseManager.deleteCreatedMeeting(meeting.getDocId()))
                            .addOnSuccessListener(v -> {
                                if (!joined && isUpcoming) {
                                    ScheduleMeetingActivity.cancelReminder(
                                            getContext(), MeetingAdapter.parseTimestamp(meeting.getDate()));
                                }
                                if (isAdded()) {
                                    Toast.makeText(getContext(),
                                            isUpcoming ? "Scheduled meeting cancelled." : "Meeting deleted.",
                                            Toast.LENGTH_SHORT).show();
                                    loadHistory();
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

    @Override
    public void onSelectionChanged(int selectedCount, boolean inSelectionMode) {
        if (!isAdded()) return;
        binding.selectionBar.setVisibility(inSelectionMode ? View.VISIBLE : View.GONE);
        binding.tvSelectedCount.setText(selectedCount + " selected");
        binding.btnDeleteSelected.setText(currentTab == TAB_SCHEDULED ? "Cancel" : "Delete");
    }

    private void confirmDeleteMultiple() {
        List<Meeting> selected = adapter.getSelectedMeetings();
        if (selected.isEmpty()) return;

        boolean isScheduledTab = (currentTab == TAB_SCHEDULED);
        boolean joined = (currentTab == TAB_JOINED);
        String actionWord = isScheduledTab ? "Cancel" : "Delete";
        String msg = actionWord + " " + selected.size() + " selected meeting"
                + (selected.size() > 1 ? "s" : "") + "?";

        new AlertDialog.Builder(requireContext())
                .setTitle(actionWord + " Selected Meetings")
                .setMessage(msg)
                .setPositiveButton(actionWord, (dialog, which) -> {
                    List<String> docIds = new ArrayList<>();
                    for (Meeting m : selected) {
                        if (!m.getDocId().isEmpty()) {
                            docIds.add(m.getDocId());
                        }
                    }
                    if (docIds.isEmpty()) {
                        adapter.clearSelection();
                        return;
                    }
                    (joined ? firebaseManager.deleteJoinedMeetingsBatch(docIds)
                            : firebaseManager.deleteCreatedMeetingsBatch(docIds))
                            .addOnSuccessListener(v -> {
                                if (!joined) {
                                    for (Meeting m : selected) {
                                        if (MeetingAdapter.isUpcoming(m.getDate())) {
                                            ScheduleMeetingActivity.cancelReminder(
                                                    getContext(), MeetingAdapter.parseTimestamp(m.getDate()));
                                        }
                                    }
                                }
                                if (isAdded()) {
                                    Toast.makeText(getContext(),
                                            docIds.size() + " meeting(s) " + (isScheduledTab ? "cancelled." : "deleted."),
                                            Toast.LENGTH_SHORT).show();
                                    adapter.clearSelection();
                                    loadHistory();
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
}

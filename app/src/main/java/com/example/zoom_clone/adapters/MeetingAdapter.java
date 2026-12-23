package com.example.zoom_clone.adapters;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.zoom_clone.R;
import com.example.zoom_clone.models.Meeting;
import com.example.zoom_clone.utils.MeetingLinkUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MeetingAdapter extends RecyclerView.Adapter<MeetingAdapter.MeetingViewHolder> {

    public interface OnMeetingClickListener {
        void onJoinClick(Meeting meeting);
        default void onDeleteClick(Meeting meeting, boolean isUpcoming) {}
        default void onSelectionChanged(int selectedCount, boolean inSelectionMode) {}
    }

    private List<Meeting> meetingList = new ArrayList<>();
    private final OnMeetingClickListener listener;
    private final Set<String> selectedKeys = new HashSet<>();
    private boolean selectionMode = false;

    public MeetingAdapter(OnMeetingClickListener listener) {
        this.listener = listener;
    }

    private static String getKey(Meeting m) {
        if (!m.getDocId().isEmpty()) return m.getDocId();
        return m.getMeetingId() + "_" + m.getDate();
    }

    public void setMeetings(List<Meeting> meetings) {
        final List<Meeting> newList = meetings != null ? new ArrayList<>(meetings) : new ArrayList<>();
        // Prune selected keys that no longer exist
        if (!selectedKeys.isEmpty()) {
            Set<String> valid = new HashSet<>();
            for (Meeting m : newList) valid.add(getKey(m));
            selectedKeys.retainAll(valid);
            if (selectedKeys.isEmpty() && selectionMode) {
                selectionMode = false;
                if (listener != null) listener.onSelectionChanged(0, false);
            }
        }
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return meetingList.size(); }
            @Override public int getNewListSize() { return newList.size(); }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                return getKey(meetingList.get(oldPos)).equals(getKey(newList.get(newPos)));
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                Meeting o = meetingList.get(oldPos);
                Meeting n = newList.get(newPos);
                return o.getName().equals(n.getName())
                        && o.getDate().equals(n.getDate())
                        && o.getPassword().equals(n.getPassword())
                        && o.getHostName().equals(n.getHostName())
                        && o.getMeetingId().equals(n.getMeetingId());
            }
        });
        meetingList = newList;
        diffResult.dispatchUpdatesTo(this);
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public int getSelectedCount() {
        return selectedKeys.size();
    }

    public List<Meeting> getSelectedMeetings() {
        List<Meeting> selected = new ArrayList<>();
        for (Meeting m : meetingList) {
            if (selectedKeys.contains(getKey(m))) {
                selected.add(m);
            }
        }
        return selected;
    }

    public void selectAll() {
        if (meetingList.isEmpty()) return;
        selectionMode = true;
        selectedKeys.clear();
        for (Meeting m : meetingList) {
            selectedKeys.add(getKey(m));
        }
        notifyDataSetChanged();
        if (listener != null) listener.onSelectionChanged(selectedKeys.size(), true);
    }

    public void clearSelection() {
        selectionMode = false;
        selectedKeys.clear();
        notifyDataSetChanged();
        if (listener != null) listener.onSelectionChanged(0, false);
    }

    public void toggleSelection(Meeting meeting) {
        String key = getKey(meeting);
        if (selectedKeys.contains(key)) {
            selectedKeys.remove(key);
        } else {
            selectedKeys.add(key);
        }
        if (selectedKeys.isEmpty()) {
            selectionMode = false;
        }
        notifyDataSetChanged();
        if (listener != null) listener.onSelectionChanged(selectedKeys.size(), selectionMode);
    }

    public static long parseTimestamp(String dateStr) {
        try {
            return Long.parseLong(dateStr);
        } catch (Exception e) {
            return 0L;
        }
    }

    public static String formatTimestamp(String dateStr) {
        long ts = parseTimestamp(dateStr);
        if (ts <= 0L) return dateStr != null ? dateStr : "";
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        return sdf.format(new Date(ts));
    }

    public static boolean isUpcoming(String dateStr) {
        return parseTimestamp(dateStr) > System.currentTimeMillis();
    }

    @NonNull
    @Override
    public MeetingViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_meeting, parent, false);
        return new MeetingViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MeetingViewHolder holder, int position) {
        Meeting meeting = meetingList.get(position);
        boolean isSelected = selectedKeys.contains(getKey(meeting));
        holder.bind(meeting, isSelected, selectionMode, listener, this);
    }

    @Override
    public int getItemCount() {
        return meetingList.size();
    }

    static class MeetingViewHolder extends RecyclerView.ViewHolder {
        private final CardView cardMeeting;
        private final CheckBox cbSelect;
        private final TextView tvTitle;
        private final TextView tvScheduledBadge;
        private final TextView tvDate;
        private final TextView tvId;
        private final TextView tvHost;
        private final LinearLayout layoutCardActions;
        private final Button btnDeleteMeeting;
        private final Button btnCopyCode;
        private final Button btnShareMeeting;
        private final Button btnJoin;

        public MeetingViewHolder(@NonNull View itemView) {
            super(itemView);
            cardMeeting = itemView.findViewById(R.id.cardMeeting);
            cbSelect = itemView.findViewById(R.id.cbSelectMeeting);
            tvTitle = itemView.findViewById(R.id.tvMeetingTitle);
            tvScheduledBadge = itemView.findViewById(R.id.tvScheduledBadge);
            tvDate = itemView.findViewById(R.id.tvMeetingDate);
            tvId = itemView.findViewById(R.id.tvMeetingId);
            tvHost = itemView.findViewById(R.id.tvHostName);
            layoutCardActions = itemView.findViewById(R.id.layoutCardActions);
            btnDeleteMeeting = itemView.findViewById(R.id.btnDeleteMeeting);
            btnCopyCode = itemView.findViewById(R.id.btnCopyCode);
            btnShareMeeting = itemView.findViewById(R.id.btnShareMeeting);
            btnJoin = itemView.findViewById(R.id.btnJoin);
        }

        public void bind(Meeting meeting, boolean isSelected, boolean selectionMode,
                         OnMeetingClickListener listener, MeetingAdapter adapter) {
            String title = meeting.getName().isEmpty() ? "Meeting" : meeting.getName();
            String formattedDate = formatTimestamp(meeting.getDate());
            boolean upcoming = isUpcoming(meeting.getDate());

            tvTitle.setText(title);
            tvId.setText("Code: " + meeting.getMeetingId());
            tvHost.setText("Host: " + meeting.getHostName());
            tvDate.setText(formattedDate);

            tvScheduledBadge.setVisibility(upcoming ? View.VISIBLE : View.GONE);
            btnJoin.setText(upcoming ? "Start" : "Join");
            btnDeleteMeeting.setText(upcoming ? "Cancel" : "Delete");

            cbSelect.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
            cbSelect.setChecked(isSelected);
            layoutCardActions.setVisibility(selectionMode ? View.GONE : View.VISIBLE);

            int bgColor = isSelected
                    ? Color.parseColor("#E0ECFF")
                    : ContextCompat.getColor(itemView.getContext(), R.color.card_background);
            cardMeeting.setCardBackgroundColor(bgColor);

            cardMeeting.setOnClickListener(v -> {
                if (selectionMode) {
                    adapter.toggleSelection(meeting);
                }
            });

            cardMeeting.setOnLongClickListener(v -> {
                if (!adapter.isSelectionMode()) {
                    adapter.selectionMode = true;
                }
                adapter.toggleSelection(meeting);
                return true;
            });

            btnDeleteMeeting.setOnClickListener(v -> {
                if (listener != null) listener.onDeleteClick(meeting, upcoming);
            });

            btnCopyCode.setOnClickListener(v ->
                    MeetingLinkUtils.copyMeetingCode(v.getContext(), meeting.getMeetingId()));

            btnShareMeeting.setOnClickListener(v ->
                    MeetingLinkUtils.shareScheduledMeetingLink(
                            v.getContext(),
                            title,
                            meeting.getMeetingId(),
                            meeting.getPassword(),
                            upcoming ? formattedDate : null));

            btnJoin.setOnClickListener(v -> {
                if (listener != null) listener.onJoinClick(meeting);
            });
        }
    }
}

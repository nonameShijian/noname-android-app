package com.widget.noname.function.functionimport.subfragment;

import static android.content.Context.MODE_PRIVATE;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.kongzue.dialogx.DialogX;
import com.kongzue.dialogx.dialogs.MessageDialog;
import com.kongzue.dialogx.util.DialogListBuilder;
import com.widget.noname.TutorialFragment;
import com.widget.noname.common.util.TutorialConstant;
import com.widget.noname.tutorial.Tutorial;
import com.widget.noname.function.functionlibrary.adapter.MessageRecyclerAdapter;
import com.widget.noname.function.functionlibrary.data.ImportEventViewModel;
import com.widget.noname.function.functionlibrary.data.LogEntry;
import com.widget.noname.function.functionimport.R;
import com.widget.noname.common.util.DialogXUtil;

import java.util.HashSet;
import java.util.Set;

public class ImportFileFragment extends TutorialFragment {
    private static final String TAG = "ImportFileFragment";

    private RecyclerView messageRecyclerView = null;

    private MessageRecyclerAdapter adapter = null;

    private Handler handler = null;

    private static final int MSG_UPDATE_SCREEN_MESSAGE = 3;

    private ImportEventViewModel viewModel;

    // 用 timestamp 当 ID
    private final Set<Long> shownLogIds = new HashSet<>();

    protected int getFragmentPosition() {
        return 0;
    }

    @NonNull
    @Override
    protected Tutorial buildTutorial() {
        return Tutorial
                .builder(TutorialConstant.TUTORIAL_IN_FUNCTION_IMPORT_IMPORT_FILE_FRAGMENT,
                        com.widget.noname.function.functionlibrary.R.string.tutorial_page_import_file)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_import_file_01)
                .message(com.widget.noname.function.functionlibrary.R.string.tutorial_import_file_03)
                .markdown(com.widget.noname.function.functionlibrary.R.string.tutorial_import_file_05)
                .build();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sub_fragment_import_file_layout, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        handler = new ImportFileHandler(Looper.getMainLooper());

        messageRecyclerView = view.findViewById(R.id.message_recycler);
        adapter = new MessageRecyclerAdapter();
        initMessageAdapter();
        // adapter.setListener(this);

        LinearLayoutManager mLinearLayoutManager = new LinearLayoutManager(getContext(), LinearLayoutManager.VERTICAL, false);
        messageRecyclerView.setLayoutManager(mLinearLayoutManager);
        messageRecyclerView.setAdapter(adapter);

        viewModel = new ViewModelProvider(requireActivity()).get(ImportEventViewModel.class);
        // 观察日志消息
        viewModel.getLogList().observe(getViewLifecycleOwner(), entries -> {
            for (LogEntry entry : entries) {
                if (!shownLogIds.contains(entry.getId())) {
                    addMessageToScreen(entry.getMessage());
                    shownLogIds.add(entry.getId());
                }
            }
        });
    }

    private void initMessageAdapter() {
        adapter.addMessage(getContext().getString(com.widget.noname.function.functionlibrary.R.string.import_progress_importing_file));
    }

    public void addMessageToScreen(String msg) {
        Message message = handler.obtainMessage();
        message.what = MSG_UPDATE_SCREEN_MESSAGE;
        message.obj = msg;
        message.sendToTarget();
    }

    private class ImportFileHandler extends Handler {
        public ImportFileHandler(Looper looper) {
            super(looper);
        }

        @Override
        public void handleMessage(@NonNull Message msg) {
            super.handleMessage(msg);

            if (msg.what == MSG_UPDATE_SCREEN_MESSAGE) {
                adapter.addMessage(String.valueOf(msg.obj));
                messageRecyclerView.smoothScrollToPosition(adapter.getItemCount() - 1);
            }
        }
    }
}

package com.widget.noname.function.functionimport.subfragment;

import static android.content.Context.MODE_PRIVATE;

import android.os.Bundle;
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

import java.util.HashMap;
import java.util.Map;

public class ImportFileFragment extends TutorialFragment {
    private static final String TAG = "ImportFileFragment";

    private RecyclerView messageRecyclerView = null;

    private MessageRecyclerAdapter adapter = null;

    private ImportEventViewModel viewModel;

    /** log 条目 id -> adapter 位置，动态进度行按 id 原地更新而不是追加 */
    private final Map<Long, Integer> logPositions = new HashMap<>();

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
        // 整页套主题：本页原本完全没有主题化，换深色主题时会是一整块白底
        com.widget.noname.theme.ThemedStyler.applyPageTheme(view, requireContext(), false);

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
            boolean added = false;
            for (LogEntry entry : entries) {
                Integer position = logPositions.get(entry.getId());
                if (position == null) {
                    int newPosition = adapter.getItemCount();
                    adapter.addMessage(entry.getMessage());
                    logPositions.put(entry.getId(), newPosition);
                    added = true;
                } else {
                    // 已存在的条目（进度 / 当前文件）原地更新文字，不新增行
                    adapter.updateMessage(position, entry.getMessage());
                }
            }
            if (added) {
                messageRecyclerView.scrollToPosition(adapter.getItemCount() - 1);
            }
        });
    }

    private void initMessageAdapter() {
        adapter.addMessage(getContext().getString(com.widget.noname.function.functionlibrary.R.string.import_progress_importing_file));
    }
}

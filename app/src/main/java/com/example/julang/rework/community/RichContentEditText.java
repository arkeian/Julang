package com.example.julang.rework.community;

import android.content.ClipData;
import android.content.Context;
import android.net.Uri;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.core.view.ContentInfoCompat;
import androidx.core.view.OnReceiveContentListener;
import androidx.core.view.ViewCompat;

/**
 * EditText supporting native Samsung Keyboard & Gboard GIF/image rich content insertion
 * via ViewCompat.setOnReceiveContentListener without deprecated CommitContentInfo plumbing.
 */
public class RichContentEditText extends AppCompatEditText {

    public interface OnRichMediaListener {
        void onRichMediaInserted(@NonNull Uri contentUri, @Nullable String mimeType);
    }

    private static final String[] MIME_TYPES = new String[]{
            "image/gif",
            "image/png",
            "image/jpeg",
            "image/webp"
    };

    @Nullable private OnRichMediaListener richMediaListener;

    public RichContentEditText(@NonNull Context context) {
        this(context, null);
    }

    public RichContentEditText(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.appcompat.R.attr.editTextStyle);
    }

    public RichContentEditText(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        ViewCompat.setOnReceiveContentListener(this, MIME_TYPES, new OnReceiveContentListener() {
            @Nullable
            @Override
            public ContentInfoCompat onReceiveContent(
                    @NonNull android.view.View view,
                    @NonNull ContentInfoCompat payload) {
                ClipData clip = payload.getClip();
                if (clip != null && richMediaListener != null) {
                    for (int i = 0; i < clip.getItemCount(); i++) {
                        Uri uri = clip.getItemAt(i).getUri();
                        if (uri != null) {
                            String mime = getContext().getContentResolver().getType(uri);
                            richMediaListener.onRichMediaInserted(uri, mime);
                        }
                    }
                }
                return payload.partition(item -> item.getUri() != null).second;
            }
        });
    }

    public void setOnRichMediaListener(@Nullable OnRichMediaListener listener) {
        this.richMediaListener = listener;
    }
}

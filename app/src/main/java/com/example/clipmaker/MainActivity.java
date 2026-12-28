package com.example.clipmaker;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;

public class MainActivity extends Activity {
    private static final int PICK = 1, SAVE = 2, PICK_MUSIC = 3;
    private Uri music;
    private Spinner speedBox;
    private final double[] speeds = {1.0, 0.5, 2.0};
    private Uri input;
    private File temp;
    private VideoView video;
    private EditText start, end;
    private TextView status;
    private Button cut;

    private static final int PHOTO = 4, COLLAGE = 5, SAVE_IMAGE = 6;
    private boolean atHome;
    private int turn;
    private boolean mute;
    private FrameLayout layers;
    private FrameLayout frame;
    private ImageView picture;
    private android.graphics.Bitmap output;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        showHome();
    }

    @Override
    public void onBackPressed() {
        if (atHome) {
            super.onBackPressed();
        } else {
            showHome();
        }
    }

    private void showHome() {
        atHome = true;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);
        root.setGravity(android.view.Gravity.CENTER);
        root.setBackgroundColor(0xFF121222);
        String[] names = {"🎬 ویډیو", "🖼 عکس", "🧩 کولاژ"};
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            Button b = new Button(this);
            b.setText(names[i]);
            b.setTextSize(28);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (n == 0) showVideo();
                    else showEditor(n == 2);
                }
            });
            root.addView(b, new LinearLayout.LayoutParams(-1, 280));
        }
        style(root);
        setContentView(root);
    }

    private void showEditor(final boolean collage) {
        atHome = false;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);

        Button pick = new Button(this);
        pick.setText(collage ? "څو عکسونه وټاکئ (تر 6)" : "عکس وټاکئ");
        pick.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, collage);
                startActivityForResult(i, collage ? COLLAGE : PHOTO);
            }
        });
        root.addView(pick);

        frame = new FrameLayout(this);
        picture = new ImageView(this);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        View filter = new View(this);
        final TextView overlay = new TextView(this);
        overlay.setTextColor(0xFFFFFFFF);
        overlay.setTextSize(28);
        overlay.setShadowLayer(6, 2, 2, 0xFF000000);
        overlay.setGravity(android.view.Gravity.CENTER);
        frame.addView(picture, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(filter, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(overlay, new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM));
        int width = getResources().getDisplayMetrics().widthPixels - 64;
        root.addView(frame, new LinearLayout.LayoutParams(width, width));

        addColors(root, filter);

        EditText caption = new EditText(this);
        caption.setHint("لیکنه دلته ولیکئ");
        caption.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                overlay.setText(s);
            }
            public void afterTextChanged(android.text.Editable e) {}
        });
        root.addView(caption);
        status = new TextView(this);
        addFonts(root, overlay);

        Button save = new Button(this);
        save.setText("خوندي کول");
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (picture.getDrawable() == null) {
                    status.setText("لومړی عکس وټاکئ");
                    return;
                }
                output = android.graphics.Bitmap.createBitmap(frame.getWidth(),
                        frame.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
                frame.draw(new android.graphics.Canvas(output));
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/jpeg");
                i.putExtra(Intent.EXTRA_TITLE, "photo.jpg");
                startActivityForResult(i, SAVE_IMAGE);
            }
        });
        root.addView(save);
        root.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        scroll.setBackgroundColor(0xFF121222);
        style(root);
        setContentView(scroll);
    }

    private android.graphics.Bitmap load(Uri uri) throws Exception {
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = getContentResolver().openInputStream(uri);
        android.graphics.BitmapFactory.decodeStream(in, null, o);
        in.close();
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1600) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        in = getContentResolver().openInputStream(uri);
        android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in, null, o);
        in.close();
        return b;
    }

    private void showPhoto(Uri uri) {
        try {
            android.graphics.Bitmap b = load(uri);
            android.view.ViewGroup.LayoutParams lp = frame.getLayoutParams();
            lp.height = lp.width * b.getHeight() / b.getWidth();
            frame.setLayoutParams(lp);
            picture.setImageBitmap(b);
        } catch (Exception e) {
            status.setText("عکس خلاص نه شو");
        }
    }

    private void makeCollage(Intent data) {
        try {
            java.util.ArrayList<Uri> list = new java.util.ArrayList<Uri>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount() && i < 6; i++) {
                    list.add(data.getClipData().getItemAt(i).getUri());
                }
            } else {
                list.add(data.getData());
            }
            int size = 1080;
            android.graphics.Bitmap all = android.graphics.Bitmap.createBitmap(size, size,
                    android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(all);
            canvas.drawColor(0xFFFFFFFF);
            int n = list.size();
            int cols = n < 3 ? n : 2;
            int rows = (n + cols - 1) / cols;
            for (int i = 0; i < n; i++) {
                android.graphics.Bitmap b = load(list.get(i));
                int w = size / cols, h = size / rows;
                int x = (i % cols) * w, y = (i / cols) * h;
                if (i == n - 1 && i % cols == 0) w = size;
                float scale = Math.max((float) w / b.getWidth(), (float) h / b.getHeight());
                int sw = (int) (w / scale), sh = (int) (h / scale);
                int sx = (b.getWidth() - sw) / 2, sy = (b.getHeight() - sh) / 2;
                canvas.drawBitmap(b,
                        new android.graphics.Rect(sx, sy, sx + sw, sy + sh),
                        new android.graphics.Rect(x + 6, y + 6, x + w - 6, y + h - 6), null);
                b.recycle();
            }
            picture.setImageBitmap(all);
        } catch (Exception e) {
            status.setText("کولاژ جوړ نه شو");
        }
    }

    private void saveImage(Uri target) {
        try {
            OutputStream out = getContentResolver().openOutputStream(target);
            output.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, out);
            out.close();
            status.setText("عکس خوندي شو ✓");
        } catch (Exception e) {
            status.setText("خوندي نه شو: " + e.getMessage());
        }
    }

    private void addFonts(LinearLayout root, final TextView overlay) {
        Spinner fontBox = new Spinner(this);
        fontBox.setAdapter(new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[] {"عادي لیکنه",
                        "فارسي - Lalezar",
                        "فارسي - Gulzar",
                        "فارسي - Mirza",
                        "فارسي - Vazirmatn",
                        "فارسي - Markazi",
                        "فارسي - Harmattan",
                        "عربي - Amiri",
                        "عربي - Lateef",
                        "عربي - Scheherazade",
                        "عربي - Aref Ruqaa",
                        "عربي - Katibeh",
                        "عربي - Rakkas",
                        "English - Lobster",
                        "English - Pacifico",
                        "English - Bebas Neue",
                        "English - Anton",
                        "English - Righteous",
                        "English - Poppins"}) {
            @Override
            public View getView(int pos, View old, android.view.ViewGroup parent) {
                return mark((TextView) super.getView(pos, old, parent), pos);
            }

            @Override
            public View getDropDownView(int pos, View old, android.view.ViewGroup parent) {
                return mark((TextView) super.getDropDownView(pos, old, parent), pos);
            }

            private View mark(TextView t, int pos) {
                String icon = "";
                if (pos > 0) {
                    icon = new File(getFilesDir(), fontPaths[pos].replace('/', '_')).exists()
                            ? "  ✓" : "  ⬇";
                }
                t.setText(getItem(pos) + icon);
                t.setTextColor(0xFF000000);
                t.setBackgroundColor(0xFFDDDDEE);
                return t;
            }
        });
        fontBox.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                setFont(overlay, pos);
            }
            public void onNothingSelected(AdapterView<?> a) {}
        });
        root.addView(fontBox);
    }

    private void showVideo() {
        atHome = false;
        input = null;
        music = null;
        turn = 0;
        mute = false;
        LinearLayout root = column();
        root.setBackgroundColor(0xFF222222);

        LinearLayout top = new LinearLayout(this);
        cut = tool(top, "ذخیره سازی", new View.OnClickListener() {
            public void onClick(View v) { makeClip(); }
        });
        tool(top, "➜", new View.OnClickListener() {
            public void onClick(View v) { showHome(); }
        });
        root.addView(top);

        video = new VideoView(this);
        final TextView overlay = new TextView(this);
        overlay.setTextColor(0xFFFFFFFF);
        overlay.setTextSize(24);
        overlay.setShadowLayer(6, 2, 2, 0xFF000000);
        overlay.setGravity(android.view.Gravity.CENTER);
        View light = new View(this), tone = new View(this), filter = new View(this);
        FrameLayout screen = new FrameLayout(this);
        screen.addView(video, new FrameLayout.LayoutParams(-1, -1, android.view.Gravity.CENTER));
        screen.addView(light);
        screen.addView(tone);
        screen.addView(filter);
        screen.addView(overlay, new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM));
        root.addView(screen, new LinearLayout.LayoutParams(-1, 0, 1));
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF);
        status.setGravity(android.view.Gravity.CENTER);
        root.addView(status);

        LinearLayout play = new LinearLayout(this);
        tool(play, "▶ / ❚❚", new View.OnClickListener() {
            public void onClick(View v) {
                if (video.isPlaying()) video.pause(); else video.start();
            }
        });
        root.addView(play);

        // the panels that open from the tool bar
        final LinearLayout colorPanel = column();
        addSlider(colorPanel, "روښنايي", light, 0xFFFFFF, 0x000000);
        addSlider(colorPanel, "رنګ (سوړ / ګرم)", tone, 0xFF8800, 0x0066FF);
        addColors(colorPanel, filter);

        final LinearLayout textPanel = column();
        EditText caption = new EditText(this);
        caption.setHint("لیکنه دلته ولیکئ");
        caption.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { overlay.setText(s); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        textPanel.addView(caption);
        addFonts(textPanel, overlay);

        final LinearLayout speedPanel = column();
        speedBox = new Spinner(this);
        speedBox.setAdapter(new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[] {"عادي (1x)", "ورو (0.5x)", "تېز (2x)"}));
        speedPanel.addView(speedBox);

        final LinearLayout[] panels = {colorPanel, textPanel, speedPanel};
        LinearLayout all = column();
        for (LinearLayout p : panels) {
            style(p);
            p.setVisibility(View.GONE);
            all.addView(p);
        }
        speedBox.setBackgroundColor(0xFFDDDDEE);
        final ScrollView holder = new ScrollView(this);
        holder.setVisibility(View.GONE);
        holder.addView(all);

        final Timeline line = new Timeline();
        final TextView sticker = new TextView(this);
        sticker.setTextSize(64);
        sticker.setGravity(android.view.Gravity.CENTER);
        screen.addView(sticker, new FrameLayout.LayoutParams(-1, -1));
        final FrameLayout stage = screen;
        layers = screen;
        final String[] emoji = {"", "😀", "😂", "😍", "🔥", "❤️", "⭐"};
        final int[] back = {0xFF222222, 0xFF000000, 0xFFFFFFFF, 0xFF1565C0, 0xFF6A1B9A};
        final int[] next = {0, 0};

        LinearLayout bar = new LinearLayout(this);
        // a name ending in ⏳ is not working yet
        String[] names = {"✂\nپرې", "◧\nتقسیم", "🗑\nحذف", "▨\nشالید", "PIP\n⏳",
                "🎨\nفلټر", "T\nمتن", "☺\nسټیکر", "♪\nموسیقي", "⛶\nبوم ⏳",
                "⏩\nسرعت", "●\nانیمیشن ⏳", "⌗\nکراپ ⏳", "🔊\nغږ", "≋\nد غږ افکټ ⏳",
                "⁞\nنویز ⏳", "⇄\nبدلول", "▯▯\nدوبل ⏳", "⏮\nمعکوس ⏳", "⟳\nچرخش",
                "⇋\nافقي ⏳", "❄\nانجماد"};
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            tool(bar, names[i], new View.OnClickListener() {
                public void onClick(View v) {
                    int open = n == 5 ? 0 : n == 6 ? 1 : n == 10 ? 2 : -1;
                    for (int k = 0; k < panels.length; k++) {
                        panels[k].setVisibility(k == open ? View.VISIBLE : View.GONE);
                    }
                    holder.setVisibility(open >= 0 ? View.VISIBLE : View.GONE);
                    if (n == 0) status.setText("د مهال کرښې سپینې څنډې کش کړئ");
                    else if (n == 1) line.split();
                    else if (n == 2) showVideo();
                    else if (n == 3) {
                        next[0] = (next[0] + 1) % back.length;
                        stage.setBackgroundColor(back[next[0]]);
                    } else if (n == 7) {
                        next[1] = (next[1] + 1) % emoji.length;
                        sticker.setText(emoji[next[1]]);
                    } else if (n == 8) pickFile("audio/*", PICK_MUSIC);
                    else if (n == 13) {
                        mute = !mute;
                        status.setText(mute ? "اصلي غږ بند دی" : "اصلي غږ چالان دی");
                    } else if (n == 16) pickFile("video/*", PICK);
                    else if (n == 19) {
                        turn = (turn + 90) % 360;
                        status.setText("چرخش " + turn + "° (په خوندي کلیپ کې ښکاري)");
                    } else if (n == 21) freeze();
                    else if (open < 0) status.setText("دا برخه لا نه کار کوي");
                }
            });
        }
        HorizontalScrollView tools = new HorizontalScrollView(this);
        tools.addView(bar);
        root.addView(tools);
        root.addView(holder, new LinearLayout.LayoutParams(-1,
                getResources().getDisplayMetrics().heightPixels / 4));

        start = field("");
        end = field("");
        LinearLayout bottom = new LinearLayout(this);
        tool(bottom, "➕", new View.OnClickListener() {
            public void onClick(View v) { pickFile("video/*", PICK); }
        });
        bottom.addView(line, new LinearLayout.LayoutParams(0, 140, 1));
        root.addView(bottom);
        setContentView(root);

        final VideoView current = video;
        video.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
            public void onPrepared(android.media.MediaPlayer m) {
                line.load(input, current.getDuration());
                current.start();
            }
        });
        current.postDelayed(new Runnable() {
            public void run() {
                if (atHome || video != current) return;
                if (current.isPlaying() && line.length > 0
                        && current.getCurrentPosition() >= line.to * line.length) {
                    current.pause();
                    current.seekTo((int) (line.from * line.length));
                }
                line.invalidate();
                current.postDelayed(this, 100);
            }
        }, 100);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private Button tool(LinearLayout row, String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundDrawable(box(0x00000000));
        b.setPadding(32, 16, 32, 16);
        b.setOnClickListener(click);
        row.addView(b);
        return b;
    }

    private void askSave() {
        cut.setEnabled(true);
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/mp4");
        i.putExtra(Intent.EXTRA_TITLE, "clip.mp4");
        startActivityForResult(i, SAVE);
    }

    // draws the text, sticker and filters into the video (Media3)
    private void burn() {
        boolean needed = false;
        for (int i = 1; i < layers.getChildCount(); i++) {
            View v = layers.getChildAt(i);
            if (v instanceof TextView) {
                needed |= ((TextView) v).getText().length() > 0;
            } else {
                needed |= v.getBackground() != null;
            }
        }
        if (!needed) {
            askSave();
            return;
        }
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(temp.getAbsolutePath());
            int w = Integer.parseInt(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = Integer.parseInt(r.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            r.release();
            if ("90".equals(rot) || "270".equals(rot)) {
                int t = w;
                w = h;
                h = t;
            }

            android.graphics.Bitmap picture = android.graphics.Bitmap.createBitmap(
                    w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(picture);
            canvas.scale(w / (float) video.getWidth(), h / (float) video.getHeight());
            canvas.translate(-video.getLeft(), -video.getTop());
            for (int i = 1; i < layers.getChildCount(); i++) {
                View v = layers.getChildAt(i);
                canvas.save();
                canvas.translate(v.getLeft(), v.getTop());
                v.draw(canvas);
                canvas.restore();
            }

            androidx.media3.effect.TextureOverlay mark =
                    androidx.media3.effect.BitmapOverlay.createStaticBitmapOverlay(picture);
            androidx.media3.common.Effect effect = new androidx.media3.effect.OverlayEffect(
                    com.google.common.collect.ImmutableList.of(mark));
            androidx.media3.transformer.Effects effects = new androidx.media3.transformer.Effects(
                    com.google.common.collect.ImmutableList
                            .<androidx.media3.common.audio.AudioProcessor>of(),
                    com.google.common.collect.ImmutableList.of(effect));
            androidx.media3.transformer.EditedMediaItem item =
                    new androidx.media3.transformer.EditedMediaItem.Builder(
                            androidx.media3.common.MediaItem.fromUri(Uri.fromFile(temp)))
                            .setEffects(effects)
                            .build();

            final File done = new File(getCacheDir(), "final.mp4");
            done.delete();
            status.setText("متن او فلټر ثبتېږي...");
            cut.setEnabled(false);
            new androidx.media3.transformer.Transformer.Builder(this)
                    .addListener(new androidx.media3.transformer.Transformer.Listener() {
                        @Override
                        public void onCompleted(androidx.media3.transformer.Composition c,
                                androidx.media3.transformer.ExportResult result) {
                            temp = done;
                            askSave();
                        }

                        @Override
                        public void onError(androidx.media3.transformer.Composition c,
                                androidx.media3.transformer.ExportResult result,
                                androidx.media3.transformer.ExportException e) {
                            show("تېروتنه: " + e.getErrorCodeName());
                        }
                    })
                    .build()
                    .start(item, done.getAbsolutePath());
        } catch (Exception e) {
            show("تېروتنه: " + e.getMessage());
        }
    }

    private void freeze() {
        if (input == null) {
            status.setText("لومړی ویډیو وټاکئ");
            return;
        }
        try {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(this, input);
            output = r.getFrameAtTime(video.getCurrentPosition() * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST);
            r.release();
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/jpeg");
            i.putExtra(Intent.EXTRA_TITLE, "frame.jpg");
            startActivityForResult(i, SAVE_IMAGE);
        } catch (Exception e) {
            status.setText("عکس وانه خیستل شو");
        }
    }

    private void pickFile(String type, int code) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType(type);
        startActivityForResult(i, code);
    }

    private class Timeline extends View {
        float from = 0, to = 1;
        int length = 0, drag;
        android.graphics.Bitmap[] thumbs = new android.graphics.Bitmap[8];
        final android.graphics.Paint paint = new android.graphics.Paint();

        Timeline() { super(MainActivity.this); }

        void load(final Uri uri, int duration) {
            length = duration;
            from = 0;
            to = 1;
            update();
            new Thread(new Runnable() {
                public void run() {
                    try {
                        MediaMetadataRetriever r = new MediaMetadataRetriever();
                        r.setDataSource(MainActivity.this, uri);
                        for (int i = 0; i < 8; i++) {
                            android.graphics.Bitmap b = r.getFrameAtTime(length * 1000L * i / 8);
                            if (b != null) thumbs[i] =
                                    android.graphics.Bitmap.createScaledBitmap(b, 90, 120, true);
                            postInvalidate();
                        }
                        r.release();
                    } catch (Exception e) {
                        // the timeline still works without pictures
                    }
                }
            }).start();
        }

        void split() {
            if (length == 0) return;
            float at = video.getCurrentPosition() / (float) length;
            if (at > from) {
                to = at;
                update();
                status.setText("د اوسني ځای څخه وروسته برخه لرې شوه");
            }
        }

        void update() {
            int a = (int) (from * length / 1000);
            int b = (int) Math.ceil(to * length / 1000.0);
            start.setText(String.valueOf(a));
            end.setText(String.valueOf(b));
            status.setText("پیل " + a + "s  —  پای " + b + "s");
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            int w = getWidth() - 40, h = getHeight();
            for (int i = 0; i < 8; i++) {
                if (thumbs[i] != null) c.drawBitmap(thumbs[i], null, new android.graphics.RectF(
                        20 + w * i / 8, 8, 20 + w * (i + 1) / 8, h - 8), null);
            }
            float a = 20 + from * w, b = 20 + to * w;
            paint.setColor(0xAA000000);
            c.drawRect(20, 8, a, h - 8, paint);
            c.drawRect(b, 8, 20 + w, h - 8, paint);
            paint.setColor(0xFFFFFFFF);
            c.drawRect(a - 20, 0, a, h, paint);
            c.drawRect(b, 0, b + 20, h, paint);
            c.drawRect(a, 0, b, 8, paint);
            c.drawRect(a, h - 8, b, h, paint);
            if (length > 0) {
                float x = 20 + w * video.getCurrentPosition() / (float) length;
                paint.setColor(0xFFFF3355);
                c.drawRect(x - 3, 0, x + 3, h, paint);
            }
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            if (length == 0) return true;
            float x = Math.max(0, Math.min(1, (e.getX() - 20) / (getWidth() - 40)));
            if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                drag = Math.abs(x - from) < 0.08f ? 1 : Math.abs(x - to) < 0.08f ? 2 : 0;
            }
            float gap = Math.min(1, 1000f / length);
            if (drag == 1) from = Math.max(0, Math.min(x, to - gap));
            if (drag == 2) to = Math.min(1, Math.max(x, from + gap));
            video.seekTo((int) ((drag == 1 ? from : drag == 2 ? to : x) * length));
            if (drag != 0) update();
            invalidate();
            return true;
        }
    }

    private void addSlider(LinearLayout root, String name, final View layer,
                           final int high, final int low) {
        TextView label = new TextView(this);
        label.setText(name);
        SeekBar bar = new SeekBar(this);
        bar.setMax(200);
        bar.setProgress(100);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                int d = value - 100;
                int color = d > 0 ? high : low;
                layer.setBackgroundColor((Math.abs(d) << 24) | color);
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        root.addView(label);
        root.addView(bar);
    }

    private android.graphics.drawable.GradientDrawable box(int color) {
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(30);
        return d;
    }

    private void style(LinearLayout root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View v = root.getChildAt(i);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
            lp.setMargins(0, 10, 0, 10);
            v.setLayoutParams(lp);
            if (v instanceof Button) {
                ((Button) v).setTextColor(0xFFFFFFFF);
                v.setBackgroundDrawable(box(0xFF5E35B1));
                v.setPadding(24, 28, 24, 28);
            } else if (v instanceof EditText) {
                ((EditText) v).setTextColor(0xFFFFFFFF);
                ((EditText) v).setHintTextColor(0xFF9999AA);
                v.setBackgroundDrawable(box(0xFF232340));
                v.setPadding(32, 28, 32, 28);
            } else if (v instanceof TextView) {
                ((TextView) v).setTextColor(0xFFFFFFFF);
            } else if (v instanceof Spinner) {
                v.setBackgroundDrawable(box(0xFFDDDDEE));
                v.setPadding(24, 16, 24, 16);
            }
        }
    }

    private final String[] fontPaths = {"",
            "lalezar/Lalezar-Regular.ttf",
            "gulzar/Gulzar-Regular.ttf",
            "mirza/Mirza-Regular.ttf",
            "vazirmatn/Vazirmatn%5Bwght%5D.ttf",
            "markazitext/MarkaziText%5Bwght%5D.ttf",
            "harmattan/Harmattan-Regular.ttf",
            "amiri/Amiri-Regular.ttf",
            "lateef/Lateef-Regular.ttf",
            "scheherazadenew/ScheherazadeNew-Regular.ttf",
            "arefruqaa/ArefRuqaa-Regular.ttf",
            "katibeh/Katibeh-Regular.ttf",
            "rakkas/Rakkas-Regular.ttf",
            "lobster/Lobster-Regular.ttf",
            "pacifico/Pacifico-Regular.ttf",
            "bebasneue/BebasNeue-Regular.ttf",
            "anton/Anton-Regular.ttf",
            "righteous/Righteous-Regular.ttf",
            "poppins/Poppins-Regular.ttf"};

    private void setFont(final TextView target, final int pos) {
        if (pos == 0) {
            target.setTypeface(android.graphics.Typeface.DEFAULT);
            return;
        }
        final File font = new File(getFilesDir(), fontPaths[pos].replace('/', '_'));
        if (font.exists()) {
            target.setTypeface(android.graphics.Typeface.createFromFile(font));
            return;
        }
        status.setText("فونټ ډاونلوډ کېږي...");
        new Thread(new Runnable() {
            public void run() {
                try {
                    java.net.URL url = new java.net.URL(
                            "https://raw.githubusercontent.com/google/fonts/main/ofl/" + fontPaths[pos]);
                    File part = new File(getFilesDir(), "font" + pos + ".part");
                    java.net.URLConnection link = url.openConnection();
                    link.setConnectTimeout(30000);
                    link.setReadTimeout(30000);
                    InputStream in = link.getInputStream();
                    OutputStream out = new FileOutputStream(part);
                    byte[] b = new byte[65536];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    in.close();
                    out.close();
                    part.renameTo(font);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            target.setTypeface(android.graphics.Typeface.createFromFile(font));
                            status.setText("فونټ خوندي شو، اوس بې نټه کار کوي");
                        }
                    });
                } catch (Exception e) {
                    show("فونټ ډاونلوډ نه شو: " + e.getClass().getSimpleName());
                }
            }
        }).start();
    }

    private void addColors(LinearLayout root, final View layer) {
        int[][] colors = {
            {0, 0},
            {0xFFF44336}, {0xFFE91E63}, {0xFF9C27B0}, {0xFF673AB7},
            {0xFF3F51B5}, {0xFF2196F3}, {0xFF00BCD4}, {0xFF009688},
            {0xFF4CAF50}, {0xFF8BC34A}, {0xFFFFEB3B}, {0xFFFF9800},
            {0xFF795548}, {0xFF607D8B}, {0xFF000000}, {0xFFFFFFFF},
            {0xFFFF5722, 0xFF9C27B0}, {0xFF2196F3, 0xFFE91E63},
            {0xFF00BCD4, 0xFF4CAF50}, {0xFFFFEB3B, 0xFFF44336},
            {0xFF3F51B5, 0xFF00BCD4}, {0xFF000000, 0xFF673AB7},
            {0xFFF44336, 0xFFFFEB3B, 0xFF4CAF50},
            {0xFF2196F3, 0xFF9C27B0, 0xFFFF9800}
        };
        LinearLayout row = new LinearLayout(this);
        String[] names = {"تورې څنډې", "آسماني", "تور"};
        final android.graphics.drawable.GradientDrawable[] effects = {
            radial(0x40FFFFFF, 0x00FFFFFF, 0xB0000000),
            radial(0x90E1F5FE, 0x6081D4FA, 0x5029B6F6),
            paint(new int[] {0xFF000000}, 140)
        };
        for (int i = 0; i < effects.length; i++) {
            final int n = i;
            Button b = new Button(this);
            b.setText(names[i]);
            b.setTextColor(0xFFFFFFFF);
            b.setBackgroundDrawable(box(i == 0 ? 0xFF444444 : i == 1 ? 0xFF039BE5 : 0xFF000000));
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    layer.setBackgroundDrawable(effects[n]);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, 120);
            lp.setMargins(8, 8, 8, 8);
            row.addView(b, lp);
        }
        for (final int[] c : colors) {
            Button b = new Button(this);
            if (c.length == 2 && c[0] == 0) {
                b.setText("✕");
                b.setBackgroundDrawable(box(0xFFCCCCCC));
            } else {
                b.setBackgroundDrawable(paint(c, 255));
            }
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    layer.setBackgroundDrawable(c.length == 2 && c[0] == 0 ? null : paint(c, 70));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(120, 120);
            lp.setMargins(8, 8, 8, 8);
            row.addView(b, lp);
        }
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.addView(row);
        root.addView(scroller);
    }

    private android.graphics.drawable.GradientDrawable radial(int center, int middle, int edge) {
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        new int[] {center, middle, edge});
        d.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        d.setGradientRadius(getResources().getDisplayMetrics().widthPixels * 0.65f);
        return d;
    }

    private android.graphics.drawable.GradientDrawable paint(int[] colors, int alpha) {
        int[] c = new int[Math.max(2, colors.length)];
        for (int i = 0; i < c.length; i++) {
            int color = colors[Math.min(i, colors.length - 1)];
            c[i] = (color & 0x00FFFFFF) | (alpha << 24);
        }
        return new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, c);
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        return e;
    }

    private void makeClip() {
        if (input == null) {
            status.setText("لومړی ویډیو وټاکئ");
            return;
        }
        final long from, to;
        try {
            from = Long.parseLong(start.getText().toString()) * 1000000L;
            to = Long.parseLong(end.getText().toString()) * 1000000L;
        } catch (NumberFormatException e) {
            status.setText("پیل او پای ولیکئ");
            return;
        }
        if (to <= from) {
            status.setText("پای باید له پیل څخه لوی وي");
            return;
        }
        final double speed = speeds[speedBox.getSelectedItemPosition()];
        cut.setEnabled(false);
        status.setText("کلیپ جوړېږي...");

        new Thread(new Runnable() {
            public void run() {
                try {
                    temp = new File(getCacheDir(), "clip.mp4");
                    trim(input, temp.getAbsolutePath(), from, to, speed);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            burn();
                        }
                    });
                } catch (Exception e) {
                    show("تېروتنه: " + e.getMessage());
                }
            }
        }).start();
    }

    private void trim(Uri uri, String out, long from, long to, double speed) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer mux = null;
        try {
            ex.setDataSource(this, uri, null);
            mux = new MediaMuxer(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            int[] map = new int[ex.getTrackCount()];
            int left = 0;
            int size = 8 * 1024 * 1024;
            for (int i = 0; i < map.length; i++) {
                map[i] = -1;
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime.startsWith("video/") || (music == null && !mute && speed == 1.0 && mime.startsWith("audio/"))) {
                    map[i] = mux.addTrack(f);
                    ex.selectTrack(i);
                    left++;
                    if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        size = Math.max(size, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE));
                    }
                }
            }

            MediaMetadataRetriever r = new MediaMetadataRetriever();
            r.setDataSource(this, uri);
            String rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            r.release();
            mux.setOrientationHint(((rot == null ? 0 : Integer.parseInt(rot)) + turn) % 360);

            MediaExtractor song = null;
            int songTrack = -1;
            if (music != null) {
                song = new MediaExtractor();
                song.setDataSource(this, music, null);
                for (int i = 0; i < song.getTrackCount() && songTrack < 0; i++) {
                    MediaFormat f = song.getTrackFormat(i);
                    if (f.getString(MediaFormat.KEY_MIME).equals("audio/mp4a-latm")) {
                        song.selectTrack(i);
                        songTrack = mux.addTrack(f);
                        if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                            size = Math.max(size, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE));
                        }
                    }
                }
                if (songTrack < 0) {
                    song.release();
                    throw new Exception("موسیقي باید M4A یا AAC وي");
                }
            }

            mux.start();
            ex.seekTo(from, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            long base = ex.getSampleTime();
            if (base < 0 || base >= to) throw new Exception("دا وخت په ویډیو کې نشته");

            ByteBuffer buf = ByteBuffer.allocate(size);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean[] done = new boolean[map.length];
            while (left > 0) {
                int track = ex.getSampleTrackIndex();
                if (track < 0) break;
                long time = ex.getSampleTime();
                if (time > to) {
                    if (!done[track]) {
                        done[track] = true;
                        left--;
                    }
                } else if (time >= base) {
                    int n = ex.readSampleData(buf, 0);
                    if (n < 0) break;
                    int flags = (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                            ? MediaCodec.BUFFER_FLAG_SYNC_FRAME : 0;
                    info.set(0, n, (long) ((time - base) / speed), flags);
                    mux.writeSampleData(map[track], buf, info);
                }
                ex.advance();
            }
            if (song != null) {
                int n;
                while ((n = song.readSampleData(buf, 0)) >= 0) {
                    long time = song.getSampleTime();
                    if (time > (long) ((to - base) / speed)) break;
                    if (time >= 0) {
                        info.set(0, n, time, MediaCodec.BUFFER_FLAG_SYNC_FRAME);
                        mux.writeSampleData(songTrack, buf, info);
                    }
                    song.advance();
                }
                song.release();
            }
            mux.stop();
        } finally {
            ex.release();
            if (mux != null) mux.release();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        if (request == PHOTO) {
            showPhoto(data.getData());
        } else if (request == COLLAGE) {
            makeCollage(data);
        } else if (request == SAVE_IMAGE) {
            saveImage(data.getData());
        } else if (request == PICK) {
            input = data.getData();
            video.setVideoURI(input);
        } else if (request == PICK_MUSIC) {
            music = data.getData();
            status.setText("موسیقي وټاکل شوه");
        } else if (request == SAVE) {
            save(data.getData());
        }
    }

    private void save(final Uri target) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    InputStream in = new FileInputStream(temp);
                    OutputStream out = getContentResolver().openOutputStream(target);
                    byte[] b = new byte[65536];
                    int n;
                    while ((n = in.read(b)) > 0) out.write(b, 0, n);
                    in.close();
                    out.close();
                    show("کلیپ خوندي شو ✓");
                } catch (Exception e) {
                    show("خوندي نه شو: " + e.getMessage());
                }
            }
        }).start();
    }

    private void show(final String text) {
        runOnUiThread(new Runnable() {
            public void run() {
                status.setText(text);
                if (cut != null) cut.setEnabled(true);
            }
        });
    }
}

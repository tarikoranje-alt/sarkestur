package com.tarik.dinle;

import android.view.View;

/** Ekranlardan biri (ana ekran, arama, liste). MainActivity bunlari yigin halinde tutar. */
abstract class Page {
    final MainActivity a;
    View view;
    Rows.Adapter adapter;

    Page(MainActivity a) {
        this.a = a;
    }

    abstract View create();

    void onShow() { }

    void onHide() { }

    void onDestroy() { }

    void onStoreChanged() {
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    void onPlayerChanged() {
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    void onDownloadsChanged() {
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    /** true donerse geri tusu islendi. */
    boolean onBack() {
        return false;
    }
}

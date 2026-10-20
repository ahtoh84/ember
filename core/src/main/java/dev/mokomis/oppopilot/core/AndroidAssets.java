// SPDX-License-Identifier: GPL-3.0-only
package dev.mokomis.oppopilot.core;

import android.content.Context;
import java.io.*;

public final class AndroidAssets implements AssetSource {
  private final Context context;

  public AndroidAssets(Context context) {
    this.context = context.getApplicationContext();
  }

  public byte[] read(String path) throws IOException {
    try (InputStream in = context.getAssets().open(path);
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      int n;
      while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
      return out.toByteArray();
    }
  }
}

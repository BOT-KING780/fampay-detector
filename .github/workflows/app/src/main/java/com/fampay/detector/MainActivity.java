@Override
    protected void onResume() {
        super.onResume();
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        boolean granted = enabled != null && enabled.contains(getPackageName());

        TextView badge = linearRoot.findViewWithTag("status_badge");
        if (badge != null) {
            float dp = getResources().getDisplayMetrics().density;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(20 * dp);

            if (granted) {
                badge.setText("● ACTIVE");
                badge.setTextColor(0xFF22C55E);
                bg.setColor(0x2622C55E);
                try {
                    if (Build.VERSION.SDK_INT >= 24) {
                        android.service.notification.NotificationListenerService.requestRebind(
                                new android.content.ComponentName(this, FamPayListener.class)
                        );
                    }
                    Intent srv = new Intent(this, FamPayListener.class);
                    if (Build.VERSION.SDK_INT >= 26) {
                        startForegroundService(srv);
                    } else {
                        startService(srv);
                    }
                } catch (Exception ignored) {
                }
            } else {
                badge.setText("● GRANT PERMISSION");
                badge.setTextColor(0xFFEF4444);
                bg.setColor(0x26EF4444);
            }
            badge.setBackground(bg);
        }
    }

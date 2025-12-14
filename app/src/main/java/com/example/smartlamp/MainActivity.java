package com.example.smartlamp;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_ENABLE_BT = 1;
    private static final int REQUEST_PERMISSIONS = 2;
    private static final UUID MY_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private BluetoothAdapter bluetoothAdapter;
    private BluetoothSocket bluetoothSocket;
    private OutputStream outputStream;

    private TextView connectionStatus;
    private Button btnConnect, btnDisconnect, btnScan, btnSendColor;
    private SeekBar seekRed, seekGreen, seekBlue, seekBrightness;
    private View colorPreview;
    private Spinner modeSpinner;
    private Spinner deviceSpinner;

    private List<BluetoothDevice> deviceList = new ArrayList<>();
    private ArrayAdapter<String> deviceAdapter;
    private ArrayAdapter<String> modeAdapter;

    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isConnected = false;

    // Алгоритмы подсветки
    private String[] modes = {
            "Статический цвет",
            "Радуга",
            "Огонь",
            "Время суток",
            "Дыхание",
            "Цветовая волна"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        checkPermissions();
        setupBluetooth();
        setupSeekBars();
        setupSpinners();
    }

    private void initViews() {
        connectionStatus = findViewById(R.id.connectionStatus);
        btnConnect = findViewById(R.id.btnConnect);
        btnDisconnect = findViewById(R.id.btnDisconnect);
        btnScan = findViewById(R.id.btnScan);
        btnSendColor = findViewById(R.id.btnSendColor);
        seekRed = findViewById(R.id.seekRed);
        seekGreen = findViewById(R.id.seekGreen);
        seekBlue = findViewById(R.id.seekBlue);
        seekBrightness = findViewById(R.id.seekBrightness);
        colorPreview = findViewById(R.id.colorPreview);
        modeSpinner = findViewById(R.id.modeSpinner);
        deviceSpinner = findViewById(R.id.deviceSpinner);

        btnConnect.setOnClickListener(v -> connectToDevice());
        btnDisconnect.setOnClickListener(v -> disconnectDevice());
        btnScan.setOnClickListener(v -> scanDevices());
        btnSendColor.setOnClickListener(v -> sendColor());
    }

    private void checkPermissions() {
        String[] permissions = {
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.ACCESS_FINE_LOCATION
        };

        List<String> permissionsNeeded = new ArrayList<>();
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                permissionsNeeded.add(permission);
            }
        }

        if (!permissionsNeeded.isEmpty()) {
            ActivityCompat.requestPermissions(this,
                    permissionsNeeded.toArray(new String[0]),
                    REQUEST_PERMISSIONS);
        }
    }

    private void setupBluetooth() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (!bluetoothAdapter.isEnabled()) {
            Intent enableBtIntent = new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE);
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                // TODO: Consider calling
                //    ActivityCompat#requestPermissions
                // here to request the missing permissions, and then overriding
                //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
                //                                          int[] grantResults)
                // to handle the case where the user grants the permission. See the documentation
                // for ActivityCompat#requestPermissions for more details.
                return;
            }
            startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT);
        }

        // Регистрация BroadcastReceiver для обнаружения устройств
        IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        registerReceiver(receiver, filter);
    }

    private void setupSeekBars() {
        SeekBar.OnSeekBarChangeListener seekBarChangeListener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateColorPreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        };

        seekRed.setOnSeekBarChangeListener(seekBarChangeListener);
        seekGreen.setOnSeekBarChangeListener(seekBarChangeListener);
        seekBlue.setOnSeekBarChangeListener(seekBarChangeListener);
        seekBrightness.setOnSeekBarChangeListener(seekBarChangeListener);

        // Установка начального цвета (белый)
        seekRed.setProgress(255);
        seekGreen.setProgress(255);
        seekBlue.setProgress(255);
        seekBrightness.setProgress(100);
    }

    private void setupSpinners() {
        // Настройка списка устройств
        deviceAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new ArrayList<String>());
        deviceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        deviceSpinner.setAdapter(deviceAdapter);

        // Настройка списка режимов
        modeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                modes);
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modeSpinner.setAdapter(modeAdapter);

        modeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (isConnected) {
                    sendMode(position);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void updateColorPreview() {
        int red = seekRed.getProgress();
        int green = seekGreen.getProgress();
        int blue = seekBlue.getProgress();
        int brightness = seekBrightness.getProgress();

        // Применяем яркость к цвету
        float brightnessFactor = brightness / 100f;
        int adjustedRed = (int)(red * brightnessFactor);
        int adjustedGreen = (int)(green * brightnessFactor);
        int adjustedBlue = (int)(blue * brightnessFactor);

        int color = Color.rgb(adjustedRed, adjustedGreen, adjustedBlue);
        colorPreview.setBackgroundColor(color);
    }

    private void scanDevices() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            // TODO: Consider calling
            //    ActivityCompat#requestPermissions
            // here to request the missing permissions, and then overriding
            //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
            //                                          int[] grantResults)
            // to handle the case where the user grants the permission. See the documentation
            // for ActivityCompat#requestPermissions for more details.
            return;
        }
        if (bluetoothAdapter.isDiscovering()) {
            bluetoothAdapter.cancelDiscovery();
        }

        deviceList.clear();
        deviceAdapter.clear();

        // Получение уже сопряженных устройств
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
            for (BluetoothDevice device : pairedDevices) {
                deviceList.add(device);
                deviceAdapter.add(device.getName() + "\n" + device.getAddress());
            }
        }

        // Начало сканирования
        if (bluetoothAdapter.startDiscovery()) {
            Toast.makeText(this, "Поиск устройств...", Toast.LENGTH_SHORT).show();
        }
    }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null && !deviceList.contains(device)) {
                    deviceList.add(device);
                    if (ActivityCompat.checkSelfPermission(MainActivity.this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                        deviceAdapter.add(device.getName() + "\n" + device.getAddress());
                    }
                }
            }
        }
    };

    private void connectToDevice() {
        int position = deviceSpinner.getSelectedItemPosition();
        if (position == -1 || position >= deviceList.size()) {
            Toast.makeText(this, "Выберите устройство", Toast.LENGTH_SHORT).show();
            return;
        }

        BluetoothDevice device = deviceList.get(position);

        new Thread(() -> {
            try {
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                    bluetoothSocket = device.createRfcommSocketToServiceRecord(MY_UUID);
                    bluetoothAdapter.cancelDiscovery();
                    bluetoothSocket.connect();
                    outputStream = bluetoothSocket.getOutputStream();

                    handler.post(() -> {
                        isConnected = true;
                        connectionStatus.setText("Подключено: " + device.getName());
                        btnConnect.setEnabled(false);
                        btnDisconnect.setEnabled(true);
                        Toast.makeText(MainActivity.this, "Подключено успешно", Toast.LENGTH_SHORT).show();
                    });
                }
            } catch (IOException e) {
                handler.post(() -> {
                    Toast.makeText(MainActivity.this, "Ошибка подключения", Toast.LENGTH_SHORT).show();
                });
                try {
                    bluetoothSocket.close();
                } catch (IOException closeException) {
                    closeException.printStackTrace();
                }
            }
        }).start();
    }

    private void disconnectDevice() {
        new Thread(() -> {
            try {
                if (bluetoothSocket != null) {
                    bluetoothSocket.close();
                }
                if (outputStream != null) {
                    outputStream.close();
                }

                handler.post(() -> {
                    isConnected = false;
                    connectionStatus.setText("Не подключено");
                    btnConnect.setEnabled(true);
                    btnDisconnect.setEnabled(false);
                    Toast.makeText(MainActivity.this, "Отключено", Toast.LENGTH_SHORT).show();
                });
            } catch (IOException e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void sendColor() {
        if (!isConnected || outputStream == null) {
            Toast.makeText(this, "Сначала подключитесь к устройству", Toast.LENGTH_SHORT).show();
            return;
        }

        int red = seekRed.getProgress();
        int green = seekGreen.getProgress();
        int blue = seekBlue.getProgress();
        int brightness = seekBrightness.getProgress();

        String command = String.format("COLOR:%d:%d:%d:%d\n", red, green, blue, brightness);
        sendCommand(command);
    }

    private void sendMode(int mode) {
        if (!isConnected) return;

        String command = "MODE:" + mode + "\n";
        sendCommand(command);

        // Если выбран режим "Время суток", отправляем текущее время
        if (mode == 3) { // "Время суток"
            sendTimeBasedMode();
        }
    }

    private void sendTimeBasedMode() {
        // Получаем текущий час
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String command = "TIME:" + hour + "\n";
        sendCommand(command);
    }

    private void sendCommand(String command) {
        new Thread(() -> {
            try {
                if (outputStream != null) {
                    outputStream.write(command.getBytes());
                    outputStream.flush();
                }
            } catch (IOException e) {
                handler.post(() -> {
                    Toast.makeText(MainActivity.this, "Ошибка отправки", Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (receiver != null) {
            unregisterReceiver(receiver);
        }
        disconnectDevice();
    }
}
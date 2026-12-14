package com.example.campusacessibilidade;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.RotateAnimation;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private static final LatLng UNIR_CAMPUS = new LatLng(-8.835399510834979, -63.937848368737185);
    private final String[] permissoes = {Manifest.permission.ACCESS_FINE_LOCATION};
    private final String[] categorias = {"Rampa", "Elevador", "Obstáculo"};
    private final String[] filtros = {"Todos", "Rampa", "Elevador", "Obstáculo"};

    private GoogleMap mMap;
    private BancoSQLite banco;
    private final Map<String, String[]> dadosMarcadores = new HashMap<>();

    private Spinner spinnerFiltro;
    private TextView txtInfo, txtBussola;
    private ImageView imgBussola;
    private Button btnLocalizacao;

    private SensorManager sensorManager;
    private Sensor acelerometro, bussola;
    private SensorEventListener sensorListener;
    private float ultimoGrau = 0f;
    private float[] valoresGravidade = new float[3];
    private float[] valoresBussola = new float[3];
    private float[] matrizRotacao = new float[9];
    private float[] angulos = new float[3];

    private LocationManager locationManager;
    private LocationListener locationListener;
    private boolean irParaMinhaLocal = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        banco = new BancoSQLite(this);
        spinnerFiltro = findViewById(R.id.spinnerFiltro);
        btnLocalizacao = findViewById(R.id.btnLocalizacao);
        txtInfo = findViewById(R.id.txtInfo);
        imgBussola = findViewById(R.id.imgBussola);
        txtBussola = findViewById(R.id.txtBussola);

        spinnerFiltro.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, filtros));
        spinnerFiltro.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                carregarPontos(filtros[position]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {

            }
        });
        configurarSensores();
        configurarLocalizacao();

        btnLocalizacao.setOnClickListener(v -> {
            irParaMinhaLocal = true;
            if (Permissoes.validarPermissoes(permissoes, MainActivity.this, 1)) {
                ativarGPS();
            }
        });

        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.map);
        if (mapFragment != null) mapFragment.getMapAsync(this::onMapReady);
    }

    public void onMapReady(@NonNull GoogleMap googleMap) {
        mMap = googleMap;
        mMap.getUiSettings().setZoomControlsEnabled(true);
        mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(UNIR_CAMPUS, 16f));
        carregarPontos(spinnerFiltro.getSelectedItem().toString());

        // Cadastro direto ao tocar no mapa
        mMap.setOnMapClickListener(latLng -> cadastrarDireto(latLng));

        // Consulta ao tocar no marcador
        mMap.setOnMarkerClickListener(marker -> {
            String[] p = dadosMarcadores.get(marker.getId());
            if (p != null) {
                double lat = Double.parseDouble(p[3]);
                double lon = Double.parseDouble(p[4]);
                String endereco = buscarEndereco(lat, lon);
                txtInfo.setText(p[0] + " (" + p[1] + ")\n" +
                        p[2] + "\n" +
                        "Coord: " + lat + ", " + lon + "\n" +
                        "End: " + endereco);
            }
            return false;
        });
    }

    private void cadastrarDireto(LatLng latLng) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 10);

        final EditText edtTitulo = new EditText(this);
        edtTitulo.setHint("Título");
        layout.addView(edtTitulo);

        final Spinner spnCat = new Spinner(this);
        spnCat.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, categorias));
        layout.addView(spnCat);

        final EditText edtDesc = new EditText(this);
        edtDesc.setHint("Descrição");
        layout.addView(edtDesc);

        new AlertDialog.Builder(this)
                .setTitle("Novo ponto")
                .setView(layout)
                .setPositiveButton("Salvar", (d, w) -> {
                    String titulo = edtTitulo.getText().toString().trim();
                    String cat = spnCat.getSelectedItem().toString();
                    String desc = edtDesc.getText().toString().trim();
                    if (titulo.isEmpty()) titulo = cat;
                    if (desc.isEmpty()) desc = "Sem descrição";

                    banco.inserir(titulo, cat, desc, latLng.latitude, latLng.longitude);
                    carregarPontos(spinnerFiltro.getSelectedItem().toString());
                    Toast.makeText(this, "Salvo!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void carregarPontos(String filtro) {
        if (mMap == null) return;
        mMap.clear();
        dadosMarcadores.clear();

        for (String[] p : banco.listar(filtro)) {
            LatLng pos = new LatLng(Double.parseDouble(p[3]), Double.parseDouble(p[4]));
            float cor = "Rampa".equals(p[1]) ? BitmapDescriptorFactory.HUE_GREEN
                    : "Elevador".equals(p[1]) ? BitmapDescriptorFactory.HUE_AZURE
                      : BitmapDescriptorFactory.HUE_RED;

            Marker m = mMap.addMarker(new MarkerOptions()
                    .position(pos)
                    .title(p[0])
                    .snippet(p[1])
                    .icon(BitmapDescriptorFactory.defaultMarker(cor)));
            if (m != null) dadosMarcadores.put(m.getId(), p);
        }
    }

    private String buscarEndereco(double lat, double lon) {
        try {
            Geocoder geocoder = new Geocoder(this, Locale.getDefault());
            List<Address> lista = geocoder.getFromLocation(lat, lon, 1);
            if (lista != null && !lista.isEmpty() && lista.get(0).getAddressLine(0) != null) {
                return lista.get(0).getAddressLine(0);
            }
        } catch (IOException ignored) {}
        return "Não disponível";
    }

    private void configurarLocalizacao() {
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        locationListener = new LocationListener() {
            @Override
            public void onLocationChanged(@NonNull Location loc) {
                LatLng atual = new LatLng(loc.getLatitude(), loc.getLongitude());
                if (irParaMinhaLocal && mMap != null) {
                    mMap.animateCamera(CameraUpdateFactory.newLatLngZoom(atual, 17f));
                    irParaMinhaLocal = false;
                }
            }
        };
    }

    private void ativarGPS() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 1, locationListener);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            ativarGPS();
        } else {
            irParaMinhaLocal = false;
            Toast.makeText(this, "Permissão negada: mapa e cadastro continuam ativos.", Toast.LENGTH_SHORT).show();
        }
    }

    private void configurarSensores() {
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        acelerometro = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        bussola = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);

        if (acelerometro == null || bussola == null) {
            txtBussola.setText("Sensor indisponível");
            return;
        }

        sensorListener = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
                    valoresGravidade = event.values.clone();
                } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
                    valoresBussola = event.values.clone();
                }

                if (SensorManager.getRotationMatrix(matrizRotacao, null, valoresGravidade, valoresBussola)) {
                    SensorManager.getOrientation(matrizRotacao, angulos);
                    float grau = (float) ((Math.toDegrees(angulos[0]) + 360) % 360);

                    RotateAnimation anim = new RotateAnimation(ultimoGrau, -grau,
                            Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f);
                    anim.setDuration(250);
                    anim.setFillAfter(true);
                    imgBussola.startAnimation(anim);
                    ultimoGrau = -grau;

                    int g = Math.round(grau) % 360;
                    String dir = (g >= 338 || g < 23) ? "Norte"
                            : (g < 68) ? "Nordeste"
                              : (g < 113) ? "Leste"
                                : (g < 158) ? "Sudeste"
                                  : (g < 203) ? "Sul"
                                    : (g < 248) ? "Sudoeste"
                                      : (g < 293) ? "Oeste" : "Noroeste";
                    txtBussola.setText(g + "° " + dir);
                }
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {}
        };
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (acelerometro != null && bussola != null) {
            sensorManager.registerListener(sensorListener, acelerometro, SensorManager.SENSOR_DELAY_NORMAL);
            sensorManager.registerListener(sensorListener, bussola, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null && sensorListener != null) {
            sensorManager.unregisterListener(sensorListener);
        }
        if (locationManager != null && locationListener != null) {
            locationManager.removeUpdates(locationListener);
        }
    }
}
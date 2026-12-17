package ui.editor.signalTab.actuators;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;

import com.fazecast.jSerialComm.SerialPort;
import ui.editor.signalTab.real.SourceAvailability;

/**
 * Hardware and output actuator discovery layer.
 * Inspects host platform hardware, audio DAC output lines, serial COM ports, and network stacks.
 */
public final class ActuatorDetector {

    private ActuatorDetector() {
    }

    public static Map<RealActuatorType, SourceAvailability> detectAll() {
        Map<RealActuatorType, SourceAvailability> map = new EnumMap<>(RealActuatorType.class);
        for (RealActuatorType type : RealActuatorType.values()) {
            map.put(type, detect(type));
        }
        return map;
    }

    public static SourceAvailability detect(RealActuatorType type) {
        if (type == null) {
            return SourceAvailability.unavailable("Unknown actuator type");
        }

        return switch (type) {
            case SPEAKER_PLAYBACK, MIC_TO_SPEAKER_PASSTHROUGH -> detectAudioOutputs();
            case SERIAL_ACTUATOR, PWM_MOTOR_DRIVE -> detectSerialPorts();
            case TCP_ACTUATOR -> SourceAvailability.available("TCP/IP socket interface ready for actuator drive transmission", List.of("Local & Remote IP"));
            case CSV_ACTUATOR_STREAM -> SourceAvailability.available("CSV File Streamer ready for actuator drive playback", List.of("Local Storage"));
        };
    }

    public static SourceAvailability detectAudioOutputs() {
        try {
            List<String> devices = new ArrayList<>();
            AudioFormat format = new AudioFormat(44100.0f, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);

            Mixer.Info[] mixerInfos = AudioSystem.getMixerInfo();
            for (Mixer.Info mInfo : mixerInfos) {
                Mixer mixer = AudioSystem.getMixer(mInfo);
                if (mixer.isLineSupported(info)) {
                    String name = mInfo.getName();
                    if (!devices.contains(name)) {
                        if (name.toLowerCase(java.util.Locale.ROOT).contains("primary sound driver")) {
                            devices.add(0, name);
                        } else {
                            devices.add(name);
                        }
                    }
                }
            }

            if (!devices.isEmpty()) {
                return SourceAvailability.available(
                        devices.size() + " audio output device(s) detected", devices);
            }

            if (AudioSystem.isLineSupported(info)) {
                return SourceAvailability.available("Default system audio output available", List.of("Default Speaker Output"));
            }

            return SourceAvailability.unavailable("No audio output lines found. Check sound card or headphones connection.");
        } catch (Exception ex) {
            return SourceAvailability.unavailable("Audio output detection failed: " + ex.getMessage());
        }
    }

    public static SourceAvailability detectSerialPorts() {
        try {
            SerialPort[] ports = SerialPort.getCommPorts();
            if (ports == null || ports.length == 0) {
                return SourceAvailability.notDetected("No external Serial/COM actuator ports detected on system.");
            }

            List<String> portNames = new ArrayList<>();
            for (SerialPort p : ports) {
                portNames.add(p.getSystemPortName() + " (" + p.getDescriptivePortName() + ")");
            }

            return SourceAvailability.available(
                    ports.length + " serial actuator port(s) connected", portNames);
        } catch (Exception ex) {
            return SourceAvailability.unavailable("Serial discovery failed: " + ex.getMessage());
        }
    }
}

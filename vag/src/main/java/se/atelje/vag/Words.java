package se.atelje.vag;

import java.util.HashMap;

/** Våg was written in Swedish. This is the English, found by the Swedish text. */
final class Words {
    static volatile boolean english=true;
    private static final HashMap<String,String> EN=new HashMap<>();
    static final String GUIDE=
        "Tryck på den halvfyllda cirkeln för att välja svart, ljust eller rött läge.\n\nSvep i vågformen eller på en fri yta. Sidled byter spår, upp öppnar sequencern och ned visar scener. Du kan också trycka på flikarna.\n\n"+
        "Dra ett vred lodrätt. Tryck på det för finjustering. Tryck på ljudnamnet för att byta ljud. Bass klingar två oktaver ned.\n\n"+
        "Tryck på ▶ för att spela. REC spelar in i loop med närmaste sextondel, här i Våg och aldrig i inspelaren. Tryck igen för att avbryta inspelningen.\n\n"+
        "KLICK är metronomen. Den hörs bara, och kommer aldrig med i projektet eller i en exporterad fil.\n\n"+
        "I sequencern väljer du först ton eller trumma, sedan steg. Flera toner kan samsas på samma steg. Håll på ett steg för att ta bort alla dess toner.\n\n"+
        "En scen väljer ett pattern per spår. Tryck på ett spårnamn för att tysta det i scenen. Scenbyte i spel sker vid nästa takt. Kedja spelar en takt per scen i nummerordning.\n\n"+
        "Projektet sparas i telefonen. Spara en kopia före projektbyte.";
    private static void w(String... pairs){for(int i=0;i<pairs.length;i+=2)EN.put(pairs[i],pairs[i+1]);}
    static {
        w(GUIDE,"Tap the half-filled circle for the black, light or red look.\n\nSwipe on the waveform or on a free area. Sideways changes track, up opens the sequencer and down shows the scenes. The tabs do the same.\n\n"+
            "Drag a knob up or down. Tap it for fine adjustment. Tap the sound's name to change the sound. Bass plays two octaves down.\n\n"+
            "Tap ▶ to play. REC records in a loop, to the nearest sixteenth, here in Våg and never on the recorder. Tap again to stop recording.\n\n"+
            "CLICK is the metronome. It is only heard, and never becomes part of the project or an exported file.\n\n"+
            "In the sequencer, choose a note or drum first, then steps. One step can hold several notes. Hold a step to remove all its notes.\n\n"+
            "A scene chooses one pattern for each track. Tap a track's name to mute it in the scene. While playing, a new scene begins at the next bar. Chain plays one bar of each scene, in order.\n\n"+
            "The project is saved on the phone. Save a copy before you change project.");
        w("Trummor","Drums","Sinus","Sine","Triangel","Triangle","Sågtand","Saw","Puls","Pulse","Fyrkant","Square","Dubbel","Double");
        w("Vågform","Waveform","Resonans","Resonance","Volym","Volume","Slut","End","Ton","Tone","Virvel","Snare","Övrigt","Other");
        w("Klapp","Clap","Virvel 2","Snare 2","HH stängd","HH closed","HH öppen","HH open");
        w("Scener","Scenes","Scen ","Scene ","Vald ton","Note","−2 okt","−2 oct","Oktav","Octave","Läs WAV","Load WAV","Rensa","Clear","Längd","Length"," steg  ›"," steps  ›");
        w("Välj trumma och tryck på steg. Håll för att rensa.","Choose a drum and tap steps. Hold to clear.","Välj ton och tryck på steg. Håll för att rensa.","Choose a note and tap steps. Hold to clear.");
        w("Kedja på","Chain on","Kedja av","Chain off","En takt per scen","One bar per scene","I kö","Next","Kopiera …","Copy …","Tryck på spårnamnet för att tysta spåret.","Tap a track's name to mute it.");
        w("KLICK","CLICK","Ljudet är av. Tryck här för ljud.","Sound is off. Tap here for sound.","Våg, synthesizer med fyra spår","Våg, synthesizer with four tracks");
        w("Kopiera pattern från","Copy pattern from","Kopierat till ","Copied to ","Skriv över ","Replace ","Det ersätter alla steg i valt pattern.","This replaces all steps in that pattern.","Ersätt","Replace");
        w("Tonlängd i sextondelar","Note length in sixteenths","1 steg","1 step","2 steg","2 steps","3 steg","3 steps","4 steg","4 steps","6 steg","6 steps","8 steg","8 steps","12 steg","12 steps","16 steg","16 steps");
        w("Detta pattern rensas i alla scener som använder det.","This pattern is cleared in all scenes that use it.");
        w("Öppnar projekt …","Opening project …","Kunde inte läsa föregående projekt.","Could not read the last project.","Ljudutgången kunde inte starta","Could not start the sound");
        w("Ljudet används av en annan app. Försök igen.","Another app is using the sound. Try again.","Det gick inte att spara lokalt.","Could not save on the phone.");
        w("Utseende","Appearance","Svart","Black","Ljust","Light","Rött","Red","Stäng","Close","Avbryt","Cancel","Klar","Done","Ångra","Undo","Fortsätt","Continue","Ljud","Sound");
        w("Nytt tomt projekt","New empty project","Öppna projekt …","Open project …","Spara en kopia …","Save a copy …","Exportera aktuell scen som WAV","Export this scene as WAV","Exportera scener 1–8 som WAV","Export scenes 1–8 as WAV");
        w("Läs in WAV i samplern","Load WAV into the sampler","Slå på metronomen","Turn on metronome","Stäng av metronomen","Turn off metronome","Metronom på","Metronome on","Metronom av","Metronome off");
        w("Så spelar du","How to play","Återställ demoprojekt","Restore the demo project","Tysta alla toner","Silence all notes","Spela med Våg","Play with Våg");
        w("Nytt projekt?","New project?","Öppna demot?","Open the demo?","Det aktiva projektet ersätts. Spara en kopia först om du vill behålla det.","The current project is replaced. Save a copy first if you want to keep it.");
        w("Öppna ett projekt?","Open a project?","Ett inläst projekt ersätter den aktiva sessionen.","The project you open replaces the current one.","Välj fil","Choose file");
        w("Ingen filväljare hittades.","No file picker was found.","Eget ljud","Own sound","Projektet öppnades","Project opened","Sample inläst","Sample loaded","Sparade ","Saved ","Filfel. ","File error. ","Kontrollera filformatet.","Check the file format.");
        w("Ogiltigt projekt","Not a valid project","Välj ett Våg-projekt (.vag)","Choose a Våg project (.vag)","Ogiltigt sampleintervall","Not a valid sample range","Ogiltigt sample","Not a valid sample");
        w("Välj en WAV-fil i RIFF-format.","Choose a WAV file in RIFF format.","Välj en WAV-fil.","Choose a WAV file.","För stor WAV-fil. Max 30 sekunder.","The WAV file is too large. 30 seconds at most.");
        w("Välj PCM WAV eller float32 WAV i mono eller stereo, 8–192 kHz.","Choose a PCM or float32 WAV, mono or stereo, 8–192 kHz.","Välj ett ljud på högst 30 sekunder.","Choose a sound of 30 seconds at most.","Hittade inget ljud i filen.","No sound was found in the file.");
    }
    private Words(){}
    static boolean knows(String s){return EN.containsKey(s);}
    static String t(String s){if(!english||s==null)return s;String e=EN.get(s);return e==null?s:e;}
    static String[] t(String[] a){String[] b=new String[a.length];for(int i=0;i<a.length;i++)b[i]=t(a[i]);return b;}
}

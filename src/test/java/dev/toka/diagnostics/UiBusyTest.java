package dev.toka.diagnostics;

import cn.nukkit.Player;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.form.element.ElementButton;
import cn.nukkit.form.window.FormWindowSimple;
import org.junit.Test;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.*;

public class UiBusyTest {
    @Test public void aRejectedWindowKeepsTheVisibleWindowsButtonsWorking() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.showFormWindow(any())).thenReturn(7, -1);
        Ui ui = new Ui();
        var visible = new FormWindowSimple("visible", "");
        visible.addButton(new ElementButton("button"));
        var rejected = new FormWindowSimple("rejected", "");
        var calls = new AtomicInteger();
        ui.show(player, visible, response -> calls.incrementAndGet());
        ui.show(player, rejected, response -> calls.addAndGet(10));
        visible.setResponse("0");
        ui.responded(new PlayerFormRespondedEvent(player, 7, visible));
        assertEquals(1, calls.get());
    }
}

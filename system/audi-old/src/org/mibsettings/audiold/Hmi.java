/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.audiold;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.HMIService;
import de.audi.atip.hmi.event.RunnableEvent;

/** The way back to the HMI's event thread, the only one that may touch widgets. */
final class Hmi {
    static HMIService service;
    private static IFrameworkAccess framework;

    private Hmi() {
    }

    /** The system module starts before the others: the service may not be there yet, then later() asks again. */
    static void use(IFrameworkAccess access) {
        framework = access;
        HMIService now = access.getHMIService();
        if (now != null) {
            service = now;
        }
    }

    static void later(Runnable r) {
        if (service == null && framework != null) {
            use(framework);
        }
        service.getEventDispatcher().postEvent(new RunnableEvent(r));
    }

    /** This menu software has no delayed event: one thread that sleeps once. */
    static void later(final Runnable r, final long ms) {
        Thread wait = new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(ms);
                    later(r);
                } catch (Throwable error) {
                    UiLog.log("LATER_FAILED", error);
                }
            }
        }, "mib-settings-wait");
        wait.setDaemon(true);
        wait.start();
    }
}

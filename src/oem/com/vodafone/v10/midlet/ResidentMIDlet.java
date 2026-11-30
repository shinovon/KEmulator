package com.vodafone.v10.midlet;

import com.vodafone.v10.system.device.MailListener;
import com.vodafone.v10.system.device.RingStateListener;
import com.vodafone.v10.system.device.ScheduledAlarmListener;
import com.vodafone.v10.system.device.TelephonyListener;

import javax.microedition.midlet.MIDlet;

public abstract class ResidentMIDlet extends MIDlet implements MailListener, RingStateListener, ScheduledAlarmListener, TelephonyListener
{
	public abstract void hungup();

	public abstract void notice(String comment);

	public abstract void received(int type);

	public abstract void ring();

	public abstract void ringStarted();

	public abstract void ringStopped();
}

package org.jobsite.jobdiscovery.domain.model;

/** Who is looking (package 5.5): derived from the kernel actor by the ViewerResolver. */
public sealed interface Viewer permits GuestViewer, SeekerViewer, OtherUserViewer {}

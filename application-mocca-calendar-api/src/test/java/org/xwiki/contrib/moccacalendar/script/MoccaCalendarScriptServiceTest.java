/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package org.xwiki.contrib.moccacalendar.script;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.xwiki.contrib.moccacalendar.EventInstance;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.security.authorization.ContextualAuthorizationManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.store.TemporaryAttachmentException;
import org.xwiki.store.TemporaryAttachmentSessionsManager;
import org.xwiki.test.LogLevel;
import org.xwiki.test.junit5.LogCaptureExtension;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xpn.xwiki.doc.XWikiAttachment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link MoccaCalendarScriptService}.
 *
 * @version $Id$
 */
@ComponentTest
class MoccaCalendarScriptServiceTest
{
    private static final DocumentReference PLACEHOLDER_REFERENCE =
        new DocumentReference("wiki", "Main", "randomPage1234567890");

    private static final DocumentReference EVENT_REFERENCE =
        new DocumentReference("wiki", List.of("Calendar", "Meeting"), "WebHome");

    @RegisterExtension
    private LogCaptureExtension logCapture = new LogCaptureExtension(LogLevel.WARN);

    @InjectMockComponents
    private MoccaCalendarScriptService scriptService;

    @MockComponent
    private TemporaryAttachmentSessionsManager temporaryAttachmentSessionsManager;

    @MockComponent
    private ContextualAuthorizationManager contextualAuthorizationManager;

    @BeforeEach
    void setUp()
    {
        when(this.contextualAuthorizationManager.hasAccess(Right.EDIT, EVENT_REFERENCE)).thenReturn(true);
    }

    @Test
    void moveUploadedFiles() throws Exception
    {
        XWikiAttachment image = mock(XWikiAttachment.class);
        XWikiAttachment file = mock(XWikiAttachment.class);
        when(this.temporaryAttachmentSessionsManager.getUploadedAttachments(PLACEHOLDER_REFERENCE))
            .thenReturn(List.of(image, file));

        assertTrue(this.scriptService.moveUploadedFiles(PLACEHOLDER_REFERENCE, EVENT_REFERENCE));

        verify(this.temporaryAttachmentSessionsManager).temporarilyAttach(image, EVENT_REFERENCE);
        verify(this.temporaryAttachmentSessionsManager).temporarilyAttach(file, EVENT_REFERENCE);
    }

    @Test
    void moveUploadedFilesWithoutEditRight() throws Exception
    {
        when(this.contextualAuthorizationManager.hasAccess(Right.EDIT, EVENT_REFERENCE)).thenReturn(false);

        assertFalse(this.scriptService.moveUploadedFiles(PLACEHOLDER_REFERENCE, EVENT_REFERENCE));

        verify(this.temporaryAttachmentSessionsManager, never()).getUploadedAttachments(any(DocumentReference.class));
        verify(this.temporaryAttachmentSessionsManager, never()).temporarilyAttach(any(), any());
    }

    @Test
    void moveUploadedFilesToAnotherWiki() throws Exception
    {
        DocumentReference eventReference = new DocumentReference("otherWiki", List.of("Calendar", "Meeting"), "WebHome");
        when(this.contextualAuthorizationManager.hasAccess(Right.EDIT, eventReference)).thenReturn(true);

        assertFalse(this.scriptService.moveUploadedFiles(PLACEHOLDER_REFERENCE, eventReference));

        verify(this.temporaryAttachmentSessionsManager, never()).getUploadedAttachments(any(DocumentReference.class));
        verify(this.temporaryAttachmentSessionsManager, never()).temporarilyAttach(any(), any());
    }

    @Test
    void moveUploadedFilesWithoutUploadedFiles() throws Exception
    {
        when(this.temporaryAttachmentSessionsManager.getUploadedAttachments(PLACEHOLDER_REFERENCE))
            .thenReturn(List.of());

        assertTrue(this.scriptService.moveUploadedFiles(PLACEHOLDER_REFERENCE, EVENT_REFERENCE));

        verify(this.temporaryAttachmentSessionsManager, never()).temporarilyAttach(any(), any());
    }

    @Test
    void moveUploadedFilesWhenOneFails() throws Exception
    {
        XWikiAttachment image = mock(XWikiAttachment.class);
        when(image.getFilename()).thenReturn("image.png");
        XWikiAttachment file = mock(XWikiAttachment.class);
        when(this.temporaryAttachmentSessionsManager.getUploadedAttachments(PLACEHOLDER_REFERENCE))
            .thenReturn(List.of(image, file));
        doThrow(new TemporaryAttachmentException("Storage error")).when(this.temporaryAttachmentSessionsManager)
            .temporarilyAttach(image, EVENT_REFERENCE);

        // The move is best-effort: a file that can't be moved doesn't fail it.
        assertTrue(this.scriptService.moveUploadedFiles(PLACEHOLDER_REFERENCE, EVENT_REFERENCE));

        // The other files are still moved.
        verify(this.temporaryAttachmentSessionsManager).temporarilyAttach(file, EVENT_REFERENCE);
        assertEquals("Failed to move the uploaded file [image.png] from [wiki:Main.randomPage1234567890] to "
            + "[wiki:Calendar.Meeting.WebHome]. Root cause is [TemporaryAttachmentException: Storage error].",
            this.logCapture.getMessage(0));
    }

    @Test
    void removeUploadedFiles()
    {
        when(this.temporaryAttachmentSessionsManager.removeUploadedAttachments(EVENT_REFERENCE)).thenReturn(true);

        assertTrue(this.scriptService.removeUploadedFiles(EVENT_REFERENCE));
    }

    @Test
    void removeUploadedFilesWithoutUploadedFiles()
    {
        when(this.temporaryAttachmentSessionsManager.removeUploadedAttachments(EVENT_REFERENCE)).thenReturn(false);

        assertFalse(this.scriptService.removeUploadedFiles(EVENT_REFERENCE));
    }

    @Test
    void removeUploadedFilesWithoutEditRight()
    {
        when(this.contextualAuthorizationManager.hasAccess(Right.EDIT, EVENT_REFERENCE)).thenReturn(false);

        assertFalse(this.scriptService.removeUploadedFiles(EVENT_REFERENCE));

        verify(this.temporaryAttachmentSessionsManager, never()).removeUploadedAttachments(any());
    }

    @Test
    void getDescriptionPreview()
    {
        EventInstance event = new EventInstance();
        event.setDescriptionHtml("<p>text</p><p>more text</p>");

        Map<String, Object> preview = this.scriptService.getDescriptionPreview(event);

        assertEquals("<p class=\"moccacal-description-text\">text</p>", preview.get("html"));
        assertEquals(true, preview.get("truncated"));
    }
}

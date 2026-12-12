// ========== Динамика scheduleType ==========
function toggleSchedule() {
    const type = document.querySelector('input[name="scheduleType"]:checked')?.value;
    document.getElementById('sendAtBlock').style.display = type === 'ONE_TIME' ? 'block' : 'none';
    document.getElementById('cronBlock').style.display = type === 'RECURRING' ? 'block' : 'none';
}

// ========== Динамика audienceParams ==========
function toggleAudienceParams() {
    const type = document.getElementById('audienceType').value;
    document.querySelector('.param-gender').style.display = type === 'GENDER' ? 'block' : 'none';
    document.querySelector('.param-days').style.display = type === 'NO_PURCHASE_FOR_DAYS' ? 'block' : 'none';
    document.querySelector('.param-bonus').style.display = type === 'BONUS_BALANCE_GREATER_THAN' ? 'block' : 'none';
}

function collectAudienceParams() {
    const type = document.getElementById('audienceType').value;
    let params = null;
    if (type === 'GENDER') {
        params = { gender: document.getElementById('genderParam').value };
    } else if (type === 'NO_PURCHASE_FOR_DAYS') {
        params = { days: parseInt(document.getElementById('daysParam').value, 10) };
    } else if (type === 'BONUS_BALANCE_GREATER_THAN') {
        params = { bonusBalance: parseFloat(document.getElementById('bonusParam').value) };
    }
    document.getElementById('audienceParamsJson').value = params ? JSON.stringify(params) : '';
}

// ========== Вложения ==========
let attachments = [];

document.getElementById('uploadAttachmentBtn')?.addEventListener('click', async () => {
    const fileInput = document.getElementById('attachmentFile');
    const file = fileInput.files[0];
    if (!file) { alert('Выберите файл'); return; }

    const formData = new FormData();
    formData.append('file', file);

    const status = document.getElementById('uploadStatus');
    status.textContent = 'Загрузка...';

    try {
        const response = await fetch('/api/admin/campaigns/attachments/upload', {
            method: 'POST',
            body: formData
        });
        if (!response.ok) throw new Error(`HTTP ${response.status}`);

        const s3Object = await response.json();
        const type = guessType(file);
        const sortOrder = attachments.length;

        attachments.push({ s3Object, type, sortOrder, fileName: file.name });
        renderAttachments();
        status.textContent = `Загружено: ${file.name}`;
        fileInput.value = '';
    } catch (e) {
        status.textContent = `Ошибка: ${e.message}`;
    }
});

function guessType(file) {
    if (file.type.startsWith('image/')) return 'IMAGE';
    if (file.type.startsWith('video/')) return 'VIDEO';
    if (file.type.startsWith('audio/')) return 'AUDIO';
    return 'DOCUMENT';
}

function renderAttachments() {
    const tbody = document.getElementById('attachmentsBody');
    if (!tbody) return;
    tbody.innerHTML = '';
    attachments.forEach((a, i) => {
        const tr = document.createElement('tr');
        tr.innerHTML = `
            <td>${a.type}</td>
            <td>${a.fileName || a.s3Object.key}</td>
            <td>${a.sortOrder}</td>
            <td><button type="button" class="btn btn-sm btn-danger" onclick="removeAttachment(${i})">Удалить</button></td>
        `;
        tbody.appendChild(tr);
    });
    document.getElementById('attachmentsJson').value = JSON.stringify(attachments);
}

window.removeAttachment = function(i) {
    attachments.splice(i, 1);
    attachments.forEach((a, idx) => a.sortOrder = idx);
    renderAttachments();
};

// ========== Инициализация ==========
document.addEventListener('DOMContentLoaded', () => {
    toggleSchedule();
    toggleAudienceParams();

    // при отправке формы — собрать audienceParams
    document.querySelector('form')?.addEventListener('submit', () => {
        collectAudienceParams();
    });
});